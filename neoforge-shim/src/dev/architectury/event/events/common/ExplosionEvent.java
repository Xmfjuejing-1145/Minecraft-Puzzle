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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.ExplosionEvent} (fields and
 * nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p><b>诚实限制</b>：{@link #PRE} 与 {@link #DETONATE} 已按 13.0.8 形状声明；当前 forge-shim 没有
 * {@code net.minecraftforge.event.level.ExplosionEvent}（Forge 总线）触发器，自动桥接暂未接上
 * （记录残余）。mod 可通过 {@code invoker()} 主动发布。</p>
 */
public interface ExplosionEvent {

    Event<Pre> PRE = EventFactory.createEventResult(Pre.class);

    Event<Detonate> DETONATE = EventFactory.createLoop(Detonate.class);

    interface Pre {
        EventResult explode(Level level, Explosion explosion);
    }

    interface Detonate {
        void explode(Level level, Explosion explosion, List<Entity> affectedEntities);
    }
}