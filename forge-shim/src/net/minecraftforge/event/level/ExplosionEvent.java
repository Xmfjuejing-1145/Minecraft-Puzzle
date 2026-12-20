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
package net.minecraftforge.event.level;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

import java.util.List;

/**
 * Forge explosion events (1.21.1 shape).
 *
 * <p>{@link Start} mirrors the NeoForge {@code ExplosionEvent.Start} fired before the explosion
 * damages blocks/entities (cancelling defuses it); {@link Detonate} mirrors
 * {@code ExplosionEvent.Detonate} fired once the affected entity list is known. The Architectury
 * bridge maps these to {@code ExplosionEvent.PRE} and {@code ExplosionEvent.DETONATE}.</p>
 */
public abstract class ExplosionEvent extends Event {

    private final Level level;
    private final Explosion explosion;

    protected ExplosionEvent(Level level, Explosion explosion) {
        this.level = level;
        this.explosion = explosion;
    }

    public Level getLevel() {
        return level;
    }

    public Explosion getExplosion() {
        return explosion;
    }

    /** Fired before the explosion starts; cancelling prevents the explosion. */
    @Cancelable
    public static class Start extends ExplosionEvent {

        public Start(Level level, Explosion explosion) {
            super(level, explosion);
        }
    }

    /** Fired after the explosion detonated, with the entities caught in the blast. */
    public static class Detonate extends ExplosionEvent {

        private final List<Entity> affectedEntities;

        public Detonate(Level level, Explosion explosion, List<Entity> affectedEntities) {
            super(level, explosion);
            this.affectedEntities = affectedEntities;
        }

        public List<Entity> getAffectedEntities() {
            return affectedEntities;
        }
    }
}
