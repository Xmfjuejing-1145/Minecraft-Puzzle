/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.client.event;

import com.mojang.datafixers.util.Either;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge client tooltip events (1.21.1 shape).
 *
 * <p>{@link GatherComponents} is defined with the exact Forge signature so mods that listen to it
 * resolve; the tooltip pipeline bridge that posts it is tracked in {@code docs/FORGE_COMPAT.md}.</p>
 */
public abstract class RenderTooltipEvent extends Event {

    protected final ItemStack itemStack;
    protected final GuiGraphics graphics;
    protected final List<ClientTooltipComponent> components;
    protected int x;
    protected int y;
    protected Font font;

    protected RenderTooltipEvent(GuiGraphics graphics, int x, int y, Font font,
                                 List<ClientTooltipComponent> components, ItemStack itemStack) {
        this.graphics = graphics;
        this.x = x;
        this.y = y;
        this.font = font;
        this.components = components;
        this.itemStack = itemStack;
    }

    public ItemStack getItemStack() {
        return itemStack;
    }

    public GuiGraphics getGraphics() {
        return graphics;
    }

    public List<ClientTooltipComponent> getComponents() {
        return components;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public Font getFont() {
        return font;
    }

    public static class GatherComponents extends Event {

        private final ItemStack itemStack;
        private final int screenWidth;
        private final int screenHeight;
        private final List<Either<FormattedText, TooltipComponent>> tooltipElements;
        private int maxWidth;

        public GatherComponents(ItemStack itemStack, int screenWidth, int screenHeight,
                                List<Either<FormattedText, TooltipComponent>> tooltipElements,
                                int maxWidth) {
            this.itemStack = itemStack;
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.tooltipElements = tooltipElements;
            this.maxWidth = maxWidth;
        }

        public ItemStack getItemStack() {
            return itemStack;
        }

        public int getScreenWidth() {
            return screenWidth;
        }

        public int getScreenHeight() {
            return screenHeight;
        }

        public List<Either<FormattedText, TooltipComponent>> getTooltipElements() {
            return tooltipElements;
        }

        public int getMaxWidth() {
            return maxWidth;
        }

        public void setMaxWidth(int maxWidth) {
            this.maxWidth = maxWidth;
        }
    }
}