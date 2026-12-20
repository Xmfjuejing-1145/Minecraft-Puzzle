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
package dev.architectury.event.events.client;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.client.ClientTickEvent} (fields
 * and nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.ClientEventHandler.init()}: Forge
 * {@code TickEvent.ClientTickEvent.Pre/Post} → {@link #CLIENT_PRE}/{@link #CLIENT_POST} (with
 * {@link Minecraft#getInstance()}); Forge {@code TickEvent.LevelTickEvent.Pre/Post} where the
 * level is a {@link ClientLevel} → {@link #CLIENT_LEVEL_PRE}/{@link #CLIENT_LEVEL_POST}.</p>
 */
public interface ClientTickEvent<T> {

    Event<Client> CLIENT_PRE = EventFactory.createLoop(Client.class);

    Event<Client> CLIENT_POST = EventFactory.createLoop(Client.class);

    Event<ClientLevel> CLIENT_LEVEL_PRE = EventFactory.createLoop(ClientLevel.class);

    Event<ClientLevel> CLIENT_LEVEL_POST = EventFactory.createLoop(ClientLevel.class);

    void tick(T instance);

    interface Client extends ClientTickEvent<Minecraft> {
    }

    interface ClientLevel extends ClientTickEvent<net.minecraft.client.multiplayer.ClientLevel> {
    }
}