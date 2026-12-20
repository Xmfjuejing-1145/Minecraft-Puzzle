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
import net.minecraft.server.level.ServerPlayer;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.PlayerEvent}: the
 * join/quit slice of the player event surface.
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()}: {@code PLAYER_JOIN} ← Forge
 * {@code PlayerLoggedInEvent} (when the entity is a {@link ServerPlayer}), {@code PLAYER_QUIT} ←
 * Forge {@code PlayerLoggedOutEvent} (likewise).</p>
 *
 * <p><b>诚实限制</b>：13.0.8 的其余玩家事件字段（{@code PLAYER_RESPAWN}、{@code PLAYER_ADVANCEMENT}、
 * {@code PLAYER_CLONE}、{@code CRAFT_ITEM}、{@code SMELT_ITEM}、{@code PICKUP_ITEM_PRE/POST}、
 * {@code CHANGE_DIMENSION}、{@code DROP_ITEM}、{@code OPEN_MENU}、{@code CLOSE_MENU}、
 * {@code FILL_BUCKET}、{@code ATTACK_ENTITY}）在本 lane 尚未声明，引用它们的 mod 仍会
 * {@code NoSuchFieldError}；待后续切片按 13.0.8 javap 形状补齐。</p>
 */
public interface PlayerEvent {

    Event<PlayerJoin> PLAYER_JOIN = EventFactory.createLoop();

    Event<PlayerQuit> PLAYER_QUIT = EventFactory.createLoop();

    interface PlayerJoin {
        void join(ServerPlayer player);
    }

    interface PlayerQuit {
        void quit(ServerPlayer player);
    }
}