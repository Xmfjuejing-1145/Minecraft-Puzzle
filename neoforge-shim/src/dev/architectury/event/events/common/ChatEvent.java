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
package dev.architectury.event.events.common;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventResult;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.ChatEvent} (fields and
 * nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>{@link #DECORATE} mirrors the Forge-family chat decoration hook (mutable
 * {@link ChatComponent}); {@link #RECEIVED} mirrors the Forge-family chat receive hook (a
 * false/true {@link EventResult} cancels/allows the message). The current forge-shim has no
 * {@code net.minecraftforge.event.ServerChatEvent}, so the automatic bridge has no trigger yet
 * (recorded residual); mods and tests can fire both events through their {@code invoker()}.</p>
 */
public interface ChatEvent {

    Event<Decorate> DECORATE = EventFactory.createLoop(Decorate.class);

    Event<Received> RECEIVED = EventFactory.createEventResult(Received.class);

    interface Decorate {
        void decorate(ServerPlayer player, ChatComponent component);
    }

    interface Received {
        EventResult received(ServerPlayer player, Component component);
    }

    /** Mutable chat component passed to {@link Decorate} listeners. */
    interface ChatComponent {

        Component get();

        void set(Component component);
    }
}