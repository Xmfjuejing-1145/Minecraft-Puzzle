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

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge chunk-data events fired around chunk persistence (1.21.1 shape).
 *
 * <p>{@link Save} mirrors the NeoForge {@code ChunkDataEvent.Save} (chunk + level + NBT about to be
 * written); {@link Load} mirrors {@code ChunkDataEvent.Load} (chunk + NBT just read; the level may
 * be {@code null} until the chunk is attached). The Architectury bridge maps these to
 * {@code ChunkEvent.SAVE_DATA} / {@code ChunkEvent.LOAD_DATA}, forwarding {@code ServerLevel}
 * levels only.</p>
 */
public abstract class ChunkDataEvent extends Event {

    private final ChunkAccess chunk;
    private final LevelAccessor level;
    private final CompoundTag data;

    protected ChunkDataEvent(ChunkAccess chunk, LevelAccessor level, CompoundTag data) {
        this.chunk = chunk;
        this.level = level;
        this.data = data;
    }

    public ChunkAccess getChunk() {
        return chunk;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public CompoundTag getData() {
        return data;
    }

    /** Fired when a chunk's NBT is about to be written to disk. */
    public static class Save extends ChunkDataEvent {

        public Save(ChunkAccess chunk, LevelAccessor level, CompoundTag data) {
            super(chunk, level, data);
        }
    }

    /** Fired when a chunk's NBT has just been read from disk. */
    public static class Load extends ChunkDataEvent {

        public Load(ChunkAccess chunk, LevelAccessor level, CompoundTag data) {
            super(chunk, level, data);
        }
    }
}
