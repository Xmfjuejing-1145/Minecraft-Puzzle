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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.LifecycleEvent} (fields and
 * listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()}:</p>
 * <ul>
 *   <li>{@code SERVER_BEFORE_START} ← Forge {@code ServerAboutToStartEvent};</li>
 *   <li>{@code SERVER_STARTING} ← Forge {@code ServerStartingEvent};</li>
 *   <li>{@code SERVER_STARTED} ← Forge {@code ServerStartedEvent};</li>
 *   <li>{@code SERVER_STOPPING} ← Forge {@code ServerStoppingEvent};</li>
 *   <li>{@code SERVER_STOPPED} ← Forge {@code ServerStoppedEvent};</li>
 *   <li>{@code SERVER_LEVEL_LOAD / SERVER_LEVEL_UNLOAD / SERVER_LEVEL_SAVE} ← Forge
 *       {@code net.minecraftforge.event.level.LevelEvent.Load / Unload / Save} for
 *       {@link ServerLevel} levels, subscribed reflectively when those Forge event classes are
 *       present on the runtime classpath (see the honesty note below);</li>
 *   <li>{@code SETUP} ← Forge mod-bus {@code FMLCommonSetupEvent} (subscribed on the active mod
 *       container's event bus, or on every bus reported by the loader when no active container is
 *       bound yet).</li>
 * </ul>
 *
 * <p><b>诚实限制（round14-A）</b>：当前 forge-shim 没有
 * {@code net.minecraftforge.event.level.LevelEvent} 及其核心 post 点，因此
 * {@code SERVER_LEVEL_LOAD/UNLOAD/SAVE} 的反射订阅会被安全跳过，自测只验证「类缺失时安全跳过」
 * 与 {@code invoker()} 手动发布；要把它们真正接到世界加载/卸载/保存时机，需要在 forge-shim 补
 * {@code LevelEvent.Load/Unload/Save} 并在服务端世界生命周期处 post（本批范围禁止改 forge-shim，
 * 记录残余）。客户端事件 {@code ClientLifecycleEvent.CLIENT_STARTED/CLIENT_STOPPING/CLIENT_LEVEL_LOAD}
 * 见 {@code dev.architectury.event.ClientEventHandler} 的说明。</p>
 */
public interface LifecycleEvent {

    Event<ServerState> SERVER_BEFORE_START = EventFactory.createLoop(ServerState.class);

    Event<ServerState> SERVER_STARTING = EventFactory.createLoop(ServerState.class);

    Event<ServerState> SERVER_STARTED = EventFactory.createLoop(ServerState.class);

    Event<ServerState> SERVER_STOPPING = EventFactory.createLoop(ServerState.class);

    Event<ServerState> SERVER_STOPPED = EventFactory.createLoop(ServerState.class);

    Event<ServerLevelState> SERVER_LEVEL_LOAD = EventFactory.createLoop(ServerLevelState.class);

    Event<ServerLevelState> SERVER_LEVEL_UNLOAD = EventFactory.createLoop(ServerLevelState.class);

    Event<ServerLevelState> SERVER_LEVEL_SAVE = EventFactory.createLoop(ServerLevelState.class);

    Event<Runnable> SETUP = EventFactory.createLoop(Runnable.class);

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