/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
package net.minecraftforge.client.event;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.eventbus.api.Event;

import java.util.List;

/** Forge GUI overlay customization events (1.21.1 shape). */
public abstract class CustomizeGuiOverlayEvent extends Event {

    private final Window window;
    private final GuiGraphics guiGraphics;
    private final float partialTick;

    protected CustomizeGuiOverlayEvent(Window window, GuiGraphics guiGraphics, float partialTick) {
        this.window = window;
        this.guiGraphics = guiGraphics;
        this.partialTick = partialTick;
    }

    public Window getWindow() {
        return window;
    }

    public GuiGraphics getGuiGraphics() {
        return guiGraphics;
    }

    public float getPartialTick() {
        return partialTick;
    }

    /**
     * Fired when the chat HUD overlay is drawn.
     *
     * <p>Limitation: the chat overlay only draws over an in-game HUD; the title screen does not
     * render it, so the listener offset is not exercised in the headless / title-screen matrix and
     * awaits a real in-world HUD scene to verify.</p>
     */
    public static class Chat extends CustomizeGuiOverlayEvent {

        private int posX;
        private int posY;

        public Chat(Window window, GuiGraphics guiGraphics, float partialTick, int posX, int posY) {
            super(window, guiGraphics, partialTick);
            this.posX = posX;
            this.posY = posY;
        }

        public int getPosX() {
            return posX;
        }

        public void setPosX(int posX) {
            this.posX = posX;
        }

        public int getPosY() {
            return posY;
        }

        public void setPosY(int posY) {
            this.posY = posY;
        }
    }

    /**
     * Fired when the debug overlay (F3) text lists are gathered (1.21.1 shape). The left and right
     * text lists are exposed for the Architectury bridge's {@code ClientGuiEvent.DEBUG_TEXT_LEFT} /
     * {@code DEBUG_TEXT_RIGHT} hooks.
     */
    public static class DebugText extends CustomizeGuiOverlayEvent {

        private final List<String> leftTexts;
        private final List<String> rightTexts;

        public DebugText(Window window, GuiGraphics guiGraphics, float partialTick,
                         List<String> leftTexts, List<String> rightTexts) {
            super(window, guiGraphics, partialTick);
            this.leftTexts = leftTexts;
            this.rightTexts = rightTexts;
        }

        public List<String> getLeftTexts() {
            return leftTexts;
        }

        public List<String> getRightTexts() {
            return rightTexts;
        }
    }
}
