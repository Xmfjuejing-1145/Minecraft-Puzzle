/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package forgedemo;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Client-side Forge event subscribers used to verify the render / screen lifecycle bridges.
 *
 * <p>Registered on the shared game bus through {@code @Mod.EventBusSubscriber}; each screen class
 * reports once, the chat overlay reports at most once per tick, and the tooltip probe runs a
 * single {@code getTooltipLines} call around the 40th client tick.</p>
 */
@Mod.EventBusSubscriber(modid = "forgedemo", value = Dist.CLIENT)
public final class ForgeDemoClientEvents {

    private static int clientTickCounter;
    private static int lastChatReportedTick = -1;
    private static boolean tooltipProbed;
    private static final Set<String> REPORTED_SCREENS = new HashSet<>();

    private ForgeDemoClientEvents() {
    }

    @SubscribeEvent
    public static void onGatherComponents(RenderTooltipEvent.GatherComponents event) {
        System.out.println("[ForgeDemo] tooltip gather fired (no crash)");
    }

    @SubscribeEvent
    public static void onChatOverlay(CustomizeGuiOverlayEvent.Chat event) {
        // Same tick only once: the chat overlay is redrawn every frame, so suppress repeats.
        if (clientTickCounter != lastChatReportedTick) {
            lastChatReportedTick = clientTickCounter;
            System.out.println("[ForgeDemo] chat overlay customized");
        }
    }

    @SubscribeEvent
    public static void onScreenInitPost(ScreenEvent.Init.Post event) {
        String screenName = event.getScreen().getClass().getName();
        if (REPORTED_SCREENS.add(screenName)) {
            System.out.println("[ForgeDemo] screen init post (" + screenName + ")");
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        clientTickCounter++;
        if (clientTickCounter >= 40 && !tooltipProbed) {
            tooltipProbed = true;
            probeTooltipLines();
        }
    }

    /** Actively exercises the tooltip bridge: build a stone stack and ask for its tooltip lines. */
    private static void probeTooltipLines() {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            Player player = minecraft != null ? minecraft.player : null;
            ItemStack stack = new ItemStack(Items.STONE);
            List<Component> lines = stack.getTooltipLines(
                    net.minecraft.world.item.Item.TooltipContext.EMPTY, player, TooltipFlag.NORMAL);
            System.out.println("[ForgeDemo] tooltip probe lines=" + lines.size());
        } catch (Throwable failure) {
            System.out.println("[ForgeDemo] tooltip probe failed: " + failure);
        }
    }
}
