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
import net.minecraft.world.level.Level;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.LifecycleEvent} (common
 * lifecycle event surface, field names and listener interfaces verified against
 * {@code architectury-13.0.8-neoforge.jar} with {@code javap}).
 *
 * <p>Bridged from the Forge-family bus by {@code dev.architectury.event.EventHandler.init()}:
 * {@code SERVER_BEFORE_START} ← {@code ServerAboutToStartEvent}, {@code SERVER_STARTING} ←
 * {@code ServerStartingEvent}, {@code SERVER_STARTED} ← {@code ServerStartedEvent},
 * {@code SERVER_STOPPING} ← {@code ServerStoppingEvent}, {@code SERVER_STOPPED} ←
 * {@code ServerStoppedEvent}.</p>
 *
 * <p><b>诚实限制</b>：{@code SERVER_LEVEL_LOAD} / {@code SERVER_LEVEL_UNLOAD} /
 * {@code SERVER_LEVEL_SAVE} 与 {@code SETUP} 字段按 13.0.8 形状声明（mod 取字段/注册监听不会
 * NoSuchFieldError），但本 lane 暂未从 Forge 的 {@code LevelEvent.Load/Unload/Save} 或加载完成事件自动
 * 发布它们；需要时由调用方直接 {@code invoker()}。</p>
 */
public interface LifecycleEvent {

    Event<ServerState> SERVER_BEFORE_START = EventFactory.createLoop();

    Event<ServerState> SERVER_STARTING = EventFactory.createLoop();

    Event<ServerState> SERVER_STARTED = EventFactory.createLoop();

    Event<ServerState> SERVER_STOPPING = EventFactory.createLoop();

    Event<ServerState> SERVER_STOPPED = EventFactory.createLoop();

    Event<ServerLevelState> SERVER_LEVEL_LOAD = EventFactory.createLoop();

    Event<ServerLevelState> SERVER_LEVEL_UNLOAD = EventFactory.createLoop();

    Event<ServerLevelState> SERVER_LEVEL_SAVE = EventFactory.createLoop();

    Event<Runnable> SETUP = EventFactory.createLoop();

    /** A state transition carrying the affected instance. */
    interface InstanceState<T> {
        void stateChanged(T instance);
    }

    /** A level event carrying the affected level. */
    interface LevelState<T extends Level> {
        void act(T level);
    }

    interface ServerState extends InstanceState<MinecraftServer> {
    }

    interface ServerLevelState extends LevelState<ServerLevel> {
    }
}