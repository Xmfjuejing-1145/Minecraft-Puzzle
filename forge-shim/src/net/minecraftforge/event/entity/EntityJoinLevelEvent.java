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
import net.minecraft.world.level.Level;
import net.minecraftforge.event.EntityEvent;
import net.minecraftforge.eventbus.api.Cancelable;

/**
 * Forge entity-join-level event (1.21.1 shape).
 *
 * <p>Mirrors the NeoForge {@code EntityJoinLevelEvent}: fired once an entity is added to a level;
 * cancelling keeps it out of the level. The Architectury bridge maps this to
 * {@code EntityEvent.ADD} ({@code add(entity, level)}).
 */
@Cancelable
public class EntityJoinLevelEvent extends EntityEvent {

    private final Level level;

    public EntityJoinLevelEvent(Entity entity, Level level) {
        super(entity);
        this.level = level;
    }

    public Level getLevel() {
        return level;
    }
}
