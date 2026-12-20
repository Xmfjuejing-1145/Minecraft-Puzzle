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
import net.minecraft.client.player.LocalPlayer;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.client.ClientPlayerEvent} (fields
 * and nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.ClientEventHandler.init()}: Forge
 * {@code ClientPlayerNetworkEvent.LoggingIn} → {@link #CLIENT_PLAYER_JOIN},
 * {@code LoggingOut} → {@link #CLIENT_PLAYER_QUIT}, {@code Clone} → {@link #CLIENT_PLAYER_RESPAWN}
 * (old player, new player — the order used by Architectury 13.0.8's Forge bridge).</p>
 */
public interface ClientPlayerEvent {

    Event<ClientPlayerJoin> CLIENT_PLAYER_JOIN = EventFactory.createLoop(ClientPlayerJoin.class);

    Event<ClientPlayerQuit> CLIENT_PLAYER_QUIT = EventFactory.createLoop(ClientPlayerQuit.class);

    Event<ClientPlayerRespawn> CLIENT_PLAYER_RESPAWN = EventFactory.createLoop(ClientPlayerRespawn.class);

    interface ClientPlayerJoin {
        void join(LocalPlayer player);
    }

    interface ClientPlayerQuit {
        void quit(LocalPlayer player);
    }

    interface ClientPlayerRespawn {
        void respawn(LocalPlayer oldPlayer, LocalPlayer newPlayer);
    }
}