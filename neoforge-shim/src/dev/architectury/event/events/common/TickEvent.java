/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 *
 * Commercial license: see COMMERCIAL.md.
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
package dev.architectury.event.events.common;

import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.TickEvent} (field names and
 * nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()}: {@code SERVER_PRE/POST} ←
 * Forge {@code TickEvent.ServerTickEvent.Pre/Post}, {@code SERVER_LEVEL_PRE/POST} ← Forge
 * {@code TickEvent.LevelTickEvent.Pre/Post} for {@link ServerLevel} levels, {@code PLAYER_PRE/POST}
 * ← Forge {@code TickEvent.PlayerTickEvent.Pre/Post}.</p>
 *
 * <p><b>诚实限制</b>：客户端 tick/渲染事件（{@code CLIENT_PRE/POST} 等）不在本批；Forge 的
 * {@code ClientTickEvent} 由客户端桥接层发布，客户端专用 Architectury 事件待客户端 lane 补齐。</p>
 */
public interface TickEvent<T> {

    Event<Server> SERVER_PRE = EventFactory.createLoop();

    Event<Server> SERVER_POST = EventFactory.createLoop();

    Event<ServerLevelTick> SERVER_LEVEL_PRE = EventFactory.createLoop();

    Event<ServerLevelTick> SERVER_LEVEL_POST = EventFactory.createLoop();

    Event<Player> PLAYER_PRE = EventFactory.createLoop();

    Event<Player> PLAYER_POST = EventFactory.createLoop();

    void tick(T instance);

    interface Server extends TickEvent<MinecraftServer> {
    }

    interface Player extends TickEvent<net.minecraft.world.entity.player.Player> {
    }

    interface LevelTick<T> extends TickEvent<T> {
    }

    interface ServerLevelTick extends LevelTick<ServerLevel> {
    }
}