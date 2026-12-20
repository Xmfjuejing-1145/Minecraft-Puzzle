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

import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge level lifecycle events (1.21.1 shape).
 *
 * <p>{@link Load} / {@link Unload} / {@link Save} mirror the NeoForge
 * {@code net.neoforged.neoforge.event.level.LevelEvent} subclasses that Architectury's
 * {@code SERVER_LEVEL_LOAD/UNLOAD/SAVE} bridge subscribes to. The event carries the affected
 * {@link LevelAccessor}; the Architectury bridge forwards {@code ServerLevel} instances only.</p>
 */
public abstract class LevelEvent extends Event {

    private final LevelAccessor level;

    protected LevelEvent(LevelAccessor level) {
        this.level = level;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    /** Fired when a level is loaded into the server (or a client level joins the client). */
    public static class Load extends LevelEvent {

        public Load(LevelAccessor level) {
            super(level);
        }
    }

    /** Fired when a level is unloaded from the server. */
    public static class Unload extends LevelEvent {

        public Unload(LevelAccessor level) {
            super(level);
        }
    }

    /** Fired when a level is saved (before the level data is written to disk). */
    public static class Save extends LevelEvent {

        public Save(LevelAccessor level) {
            super(level);
        }
    }
}
