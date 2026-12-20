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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.EntityEvent} (fields and
 * nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()}:</p>
 * <ul>
 *   <li>{@link #LIVING_DEATH} ← Forge {@code LivingDeathEvent} (interrupting-false cancels).</li>
 *   <li>{@link #LIVING_HURT} ← Forge {@code LivingHurtEvent} (interrupting-false cancels).</li>
 * </ul>
 *
 * <p><b>诚实限制</b>：{@link #LIVING_CHECK_SPAWN}、{@link #ADD}、{@link #ENTER_SECTION}、
 * {@link #ANIMAL_TAME} 已按 13.0.8 形状声明，但当前 forge-shim 没有对应的
 * {@code LivingSpawnEvent}/{@code EntityJoinLevelEvent}/{@code EnteringSection}/{@code AnimalTameEvent}
 * Forge 总线事件，自动桥接暂无可订阅的触发器（记录残余）。</p>
 */
public interface EntityEvent {

    Event<LivingDeath> LIVING_DEATH = EventFactory.createEventResult(LivingDeath.class);

    Event<LivingHurt> LIVING_HURT = EventFactory.createEventResult(LivingHurt.class);

    Event<LivingCheckSpawn> LIVING_CHECK_SPAWN = EventFactory.createEventResult(LivingCheckSpawn.class);

    Event<Add> ADD = EventFactory.createEventResult(Add.class);

    Event<EnterSection> ENTER_SECTION = EventFactory.createLoop(EnterSection.class);

    Event<AnimalTame> ANIMAL_TAME = EventFactory.createEventResult(AnimalTame.class);

    interface LivingDeath {
        EventResult die(LivingEntity entity, DamageSource source);
    }

    interface LivingHurt {
        EventResult hurt(LivingEntity entity, DamageSource source, float amount);
    }

    interface LivingCheckSpawn {
        EventResult canSpawn(LivingEntity entity, LevelAccessor level, double x, double y, double z,
                             MobSpawnType spawnType, BaseSpawner spawner);
    }

    interface Add {
        EventResult add(Entity entity, Level level);
    }

    interface EnterSection {
        void enterSection(Entity entity, int sectionX, int sectionY, int sectionZ, int oldSectionX,
                          int oldSectionY, int oldSectionZ);
    }

    interface AnimalTame {
        EventResult tame(Animal animal, Player player);
    }
}