/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import com.mojang.blaze3d.platform.Window;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.EventBus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Bridges Forge client render / screen lifecycle events into the shared game event bus.
 *
 * <p>Glue code (see {@code net.fabricmc.fabric.impl.mixin.ForgeItemStackTooltipMixin},
 * {@code ForgeChatComponentMixin}, {@code ForgeScreenInitMixin}) calls the helpers below; every
 * helper must never throw — a failure inside a mod listener is reported and swallowed so the game
 * loop keeps going.</p>
 *
 * <p>When no listener is registered for a given event, the helpers return without touching the
 * vanilla list, pose or screen, so the behaviour is byte-identical to a non-modded client.</p>
 */
public final class ForgeClientEvents {

    /** Kept open across the HEAD/RETURN injects of {@code ChatComponent.render}. */
    private static final ThreadLocal<Boolean> CHAT_POSED = new ThreadLocal<>();

    private ForgeClientEvents() {
    }

    private static void report(String what, Throwable failure) {
        System.out.println("[Puzzle] Forge client " + what + " bridge failed: " + failure);
    }

    /**
     * @return the number of listeners registered for a concrete event type; {@code -1} when the
     *         bus does not expose the count (callers should post anyway in that case).
     */
    private static int listenerCount(Class<?> eventType) {
        try {
            return ((EventBus) MinecraftForge.EVENT_BUS).listenerCount(eventType);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    // ---- tooltip components (RenderTooltipEvent.GatherComponents) ----

    /**
     * Converts the vanilla {@code List<Component>} into the Forge
     * {@code List<Either<FormattedText, TooltipComponent>>} shape, posts the
     * {@link RenderTooltipEvent.GatherComponents} event, and converts the mod-adjusted elements back
     * to {@link Component}.
     *
     * <p>Round-trip rules:</p>
     * <ul>
     *   <li>{@code Either.left} elements that are already {@link Component} are written back in
     *   order;</li>
     *   <li>{@code Either.right} {@link TooltipComponent} entries are custom client-side components
     *   with no generic text representation. They cannot be losslessly converted back into a
     *   {@link Component}, so such entries are skipped on write-back;</li>
     *   <li>a {@code FormattedText} left element that is not a {@link Component} is skipped for the
     *   same reason.</li>
     * </ul>
     *
     * @param stack  the tooltip's item stack
     * @param lines  the vanilla tooltip lines returned by {@code ItemStack.getTooltipLines}
     * @return the original list reference when no listener ran; otherwise a new list with the
     *         write-back elements (empty when the event was cancelled, matching Forge semantics).
     */
    public static List<Component> gatherComponents(ItemStack stack, List<Component> lines,
            net.minecraft.world.item.Item.TooltipContext context, Player player, TooltipFlag flag) {
        if (stack == null || lines == null) {
            return lines;
        }
        if (listenerCount(RenderTooltipEvent.GatherComponents.class) == 0) {
            return lines;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft != null ? minecraft.getWindow() : null;
        int screenWidth = window != null ? window.getGuiScaledWidth() : 0;
        int screenHeight = window != null ? window.getGuiScaledHeight() : 0;
        // -1: unlimited maximum width; vanilla still wraps to the screen bounds.
        int maxWidth = -1;

        List<Either<FormattedText, TooltipComponent>> elements = new ArrayList<>(lines.size());
        for (Component line : lines) {
            elements.add(Either.left(line));
        }

        RenderTooltipEvent.GatherComponents event = new RenderTooltipEvent.GatherComponents(
                stack, screenWidth, screenHeight, elements, maxWidth);
        boolean canceled;
        try {
            canceled = MinecraftForge.EVENT_BUS.post(event);
        } catch (Throwable failure) {
            report("GatherComponents", failure);
            return lines;
        }

        // Real Forge: cancelling GatherComponents leaves the tooltip empty.
        if (canceled) {
            return new ArrayList<>();
        }

        List<Component> writeBack = new ArrayList<>(elements.size());
        for (Either<FormattedText, TooltipComponent> element : elements) {
            Optional<FormattedText> left = element.left();
            if (left.isPresent() && left.get() instanceof Component component) {
                writeBack.add(component);
            }
            // Either.right (TooltipComponent): skipped — see method comment.
        }
        return writeBack;
    }

    // ---- chat overlay (CustomizeGuiOverlayEvent.Chat) ----

    /**
     * HEAD of {@code ChatComponent.render}: posts the chat overlay event and, when a listener
     * changed the position, pushes a pose translated by the event's offset. The matching pop
     * happens in {@link #onChatRenderEnd(GuiGraphics)}.
     *
     * <p>Default anchor mirrors real Forge: {@code posX = 0}, {@code posY = chat.getHeight() - 40}.
     * The Y delta is divided by the chat scale, exactly like the vanilla offsetting the component
     * applies to its own messages.</p>
     */
    public static void onChatRenderStart(ChatComponent chat, GuiGraphics graphics, float partialTick) {
        if (chat == null || graphics == null) {
            return;
        }
        if (listenerCount(CustomizeGuiOverlayEvent.Chat.class) == 0) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft != null ? minecraft.getWindow() : null;
        int posX = 0;
        int posY = chat.getHeight() - 40;

        CustomizeGuiOverlayEvent.Chat event = new CustomizeGuiOverlayEvent.Chat(
                window, graphics, partialTick, posX, posY);
        try {
            MinecraftForge.EVENT_BUS.post(event);
        } catch (Throwable failure) {
            report("CustomizeGuiOverlayEvent.Chat", failure);
            return;
        }

        double scale = chat.getScale();
        double dx = event.getPosX() - posX;
        double dy = (event.getPosY() - posY) / scale;
        graphics.pose().pushPose();
        graphics.pose().translate(dx, dy, 0.0D);
        CHAT_POSED.set(Boolean.TRUE);
    }

    /** RETURN of {@code ChatComponent.render}: pops the pose pushed by {@link #onChatRenderStart}. */
    public static void onChatRenderEnd(GuiGraphics graphics) {
        if (graphics != null && Boolean.TRUE.equals(CHAT_POSED.get())) {
            graphics.pose().popPose();
            CHAT_POSED.remove();
        }
    }

    // ---- screen init (ScreenEvent.Init.Pre / Post) ----

    /** HEAD of {@code Screen.init(Minecraft, int, int)}: posts {@link ScreenEvent.Init.Pre}. */
    public static void screenInitPre(Screen screen, List<GuiEventListener> listeners,
            Consumer<GuiEventListener> add, Consumer<GuiEventListener> remove) {
        if (screen == null) {
            return;
        }
        if (listenerCount(ScreenEvent.Init.Pre.class) == 0) {
            return;
        }
        try {
            MinecraftForge.EVENT_BUS.post(new ScreenEvent.Init.Pre(screen, listeners, add, remove));
        } catch (Throwable failure) {
            report("ScreenEvent.Init.Pre", failure);
        }
    }

    /** RETURN of {@code Screen.init(Minecraft, int, int)}: posts {@link ScreenEvent.Init.Post}. */
    public static void screenInitPost(Screen screen, List<GuiEventListener> listeners,
            Consumer<GuiEventListener> add, Consumer<GuiEventListener> remove) {
        if (screen == null) {
            return;
        }
        if (listenerCount(ScreenEvent.Init.Post.class) == 0) {
            return;
        }
        try {
            MinecraftForge.EVENT_BUS.post(new ScreenEvent.Init.Post(screen, listeners, add, remove));
        } catch (Throwable failure) {
            report("ScreenEvent.Init.Post", failure);
        }
    }
}
