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
package net.minecraftforge.event.entity.player;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge container-menu open/close events (1.21.1 shape).
 *
 * <p>{@link Open} / {@link Close} mirror the NeoForge {@code PlayerContainerEvent} variants. The
 * Architectury bridge maps them to {@code PlayerEvent.OPEN_MENU} / {@code CLOSE_MENU}.</p>
 */
public abstract class PlayerContainerEvent extends Event {

    private final Player player;
    private final AbstractContainerMenu containerMenu;

    protected PlayerContainerEvent(Player player, AbstractContainerMenu containerMenu) {
        this.player = player;
        this.containerMenu = containerMenu;
    }

    public Player getPlayer() {
        return player;
    }

    public AbstractContainerMenu getContainerMenu() {
        return containerMenu;
    }

    /** Fired when a container menu is opened for the player. */
    public static class Open extends PlayerContainerEvent {

        public Open(Player player, AbstractContainerMenu containerMenu) {
            super(player, containerMenu);
        }
    }

    /** Fired when a container menu is closed for the player. */
    public static class Close extends PlayerContainerEvent {

        public Close(Player player, AbstractContainerMenu containerMenu) {
            super(player, containerMenu);
        }
    }
}
