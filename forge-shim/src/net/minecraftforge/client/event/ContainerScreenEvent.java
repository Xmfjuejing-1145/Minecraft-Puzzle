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

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge container-screen render events (1.21.1 shape).
 *
 * <p>{@link Render.Background} / {@link Render.Foreground} mirror the NeoForge
 * {@code ContainerScreenEvent.Render} variants fired around the container screen's background and
 * foreground layers. The Architectury bridge maps these to
 * {@code ClientGuiEvent.RENDER_CONTAINER_BACKGROUND} / {@code RENDER_CONTAINER_FOREGROUND}.</p>
 */
public abstract class ContainerScreenEvent extends Event {

    private final AbstractContainerScreen<?> screen;

    protected ContainerScreenEvent(AbstractContainerScreen<?> screen) {
        this.screen = screen;
    }

    public AbstractContainerScreen<?> getScreen() {
        return screen;
    }

    /** Render events around a container screen's layers. */
    public abstract static class Render extends ContainerScreenEvent {

        private final GuiGraphics guiGraphics;
        private final int mouseX;
        private final int mouseY;
        private final float partialTick;

        protected Render(AbstractContainerScreen<?> screen, GuiGraphics guiGraphics, int mouseX,
                         int mouseY, float partialTick) {
            super(screen);
            this.guiGraphics = guiGraphics;
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.partialTick = partialTick;
        }

        public GuiGraphics getGuiGraphics() {
            return guiGraphics;
        }

        public int getMouseX() {
            return mouseX;
        }

        public int getMouseY() {
            return mouseY;
        }

        public float getPartialTick() {
            return partialTick;
        }

        /** Fired before the container screen's background layer is drawn. */
        public static class Background extends Render {

            public Background(AbstractContainerScreen<?> screen, GuiGraphics guiGraphics, int mouseX,
                              int mouseY, float partialTick) {
                super(screen, guiGraphics, mouseX, mouseY, partialTick);
            }
        }

        /** Fired after the container screen's foreground layer is drawn. */
        public static class Foreground extends Render {

            public Foreground(AbstractContainerScreen<?> screen, GuiGraphics guiGraphics, int mouseX,
                              int mouseY, float partialTick) {
                super(screen, guiGraphics, mouseX, mouseY, partialTick);
            }
        }
    }
}
