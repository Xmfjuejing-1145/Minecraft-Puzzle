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
package net.minecraftforge.event.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.EntityEvent;
import net.minecraftforge.eventbus.api.Cancelable;

import java.util.List;

/**
 * Forge lightning-strike event (1.21.1 shape).
 *
 * <p>Mirrors the NeoForge {@code EntityStruckByLightningEvent}: fired when an entity is hit by a
 * lightning bolt; cancelling prevents the strike affecting the entity. The Architectury bridge
 * maps this to {@code LightningEvent.STRIKE}, forwarding the bolt, level, strike position and
 * affected entities captured on the event.</p>
 */
@Cancelable
public class EntityStruckByLightningEvent extends EntityEvent {

    private final LightningBolt lightning;
    private final Level level;
    private final Vec3 pos;
    private final List<Entity> affectedEntities;

    public EntityStruckByLightningEvent(Entity entity, LightningBolt lightning, Level level,
                                        Vec3 pos, List<Entity> affectedEntities) {
        super(entity);
        this.lightning = lightning;
        this.level = level;
        this.pos = pos;
        this.affectedEntities = affectedEntities;
    }

    public LightningBolt getLightning() {
        return lightning;
    }

    public Level getLevel() {
        return level;
    }

    public Vec3 getPos() {
        return pos;
    }

    public List<Entity> getAffectedEntities() {
        return affectedEntities;
    }
}
