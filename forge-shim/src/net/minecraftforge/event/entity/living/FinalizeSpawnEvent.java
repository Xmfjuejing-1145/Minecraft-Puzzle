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
package net.minecraftforge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Cancelable;

/**
 * Forge finalize-spawn event (1.21.1 shape).
 *
 * <p>Mirrors the NeoForge {@code FinalizeSpawnEvent}: fired when a mob is about to finalise its
 * spawn; cancelling (or a false check-spawn result) prevents the spawn. The Architectury bridge
 * maps this to {@code EntityEvent.LIVING_CHECK_SPAWN}.</p>
 */
@Cancelable
public class FinalizeSpawnEvent extends LivingEvent {

    private final LevelAccessor level;
    private final double x;
    private final double y;
    private final double z;
    private final MobSpawnType spawnType;
    private final BaseSpawner spawner;

    public FinalizeSpawnEvent(LivingEntity entity, LevelAccessor level, double x, double y, double z,
                              MobSpawnType spawnType, BaseSpawner spawner) {
        super(entity);
        this.level = level;
        this.x = x;
        this.y = y;
        this.z = z;
        this.spawnType = spawnType;
        this.spawner = spawner;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    public MobSpawnType getSpawnType() {
        return spawnType;
    }

    public BaseSpawner getSpawner() {
        return spawner;
    }
}
