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
import dev.architectury.event.events.common.LifecycleEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.client.ClientLifecycleEvent}
 * (fields and nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar}
 * with {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.ClientEventHandler.init()} (client environment
 * only): {@link #CLIENT_SETUP} ← Forge mod-bus {@code FMLClientSetupEvent}.</p>
 *
 * <p><b>诚实限制</b>：{@link #CLIENT_STARTED} / {@link #CLIENT_STOPPING} 在上游由
 * {@code MixinMinecraft} 的 {@code onStart}/{@code onStopping} 发布，本 shim 无该 mixin，也没有对应
 * Forge 总线事件；{@link #CLIENT_LEVEL_LOAD} 在上游由客户端 level 加载 mixin 发布，本 shim 没有
 * 对应 Forge 总线事件。三者已按 13.0.8 形状声明并可通过 {@code invoker()} 主动发布，但暂未自动
 * 发布（记录残余）。</p>
 */
public interface ClientLifecycleEvent {

    Event<ClientState> CLIENT_STARTED = EventFactory.createLoop(ClientState.class);

    Event<ClientState> CLIENT_STOPPING = EventFactory.createLoop(ClientState.class);

    Event<ClientLevelState> CLIENT_LEVEL_LOAD = EventFactory.createLoop(ClientLevelState.class);

    Event<ClientState> CLIENT_SETUP = EventFactory.createLoop(ClientState.class);

    interface ClientState extends LifecycleEvent.InstanceState<Minecraft> {
    }

    interface ClientLevelState extends LifecycleEvent.LevelState<ClientLevel> {
    }
}