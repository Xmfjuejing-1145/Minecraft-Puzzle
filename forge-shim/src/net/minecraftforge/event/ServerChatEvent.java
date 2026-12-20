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
package net.minecraftforge.event;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge chat event fired when a server player sends a chat message (1.21.1 shape).
 *
 * <p>{@code message} is the raw message text; {@code component} is the decorated chat component
 * that listeners may rewrite. Cancelling the event drops the message. The Architectury bridge
 * exposes the decoration hook ({@code ChatEvent.DECORATE}) and the receive hook
 * ({@code ChatEvent.RECEIVED}) off this event.</p>
 */
@Cancelable
public class ServerChatEvent extends Event {

    private final Player player;
    private final Component message;
    private Component component;

    public ServerChatEvent(Player player, Component message, Component component) {
        this.player = player;
        this.message = message;
        this.component = component;
    }

    public Player getPlayer() {
        return player;
    }

    public Component getMessage() {
        return message;
    }

    public Component getComponent() {
        return component;
    }

    public void setComponent(Component component) {
        this.component = component;
    }
}
