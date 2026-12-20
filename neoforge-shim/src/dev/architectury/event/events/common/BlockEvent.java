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
import dev.architectury.utils.value.IntValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.BlockEvent} (fields and
 * nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()}:</p>
 * <ul>
 *   <li>{@link #BREAK} ← Forge {@code BlockEvent.BreakEvent} (server player + {@link Level}; an
 *       interrupting-false result cancels the event; the passed {@link IntValue} reads/writes the
 *       event's experience-to-drop).</li>
 *   <li>{@link #PLACE} ← Forge {@code BlockEvent.EntityPlaceEvent} (and its
 *       {@code EntityMultiPlaceEvent} subclass; interrupting-false cancels).</li>
 *   <li>{@link #FALLING_LAND} — declared for API parity; the forge-shim has no
 *       {@code FallingBlockEvent} trigger yet (recorded residual).</li>
 * </ul>
 */
public interface BlockEvent {

    Event<Break> BREAK = EventFactory.createEventResult(Break.class);

    Event<Place> PLACE = EventFactory.createEventResult(Place.class);

    Event<FallingLand> FALLING_LAND = EventFactory.createLoop(FallingLand.class);

    interface Break {
        EventResult breakBlock(Level level, BlockPos pos, BlockState state, ServerPlayer player,
                               IntValue xp);
    }

    interface Place {
        EventResult placeBlock(Level level, BlockPos pos, BlockState state, Entity entity);
    }

    interface FallingLand {
        void onLand(Level level, BlockPos pos, BlockState state, BlockState landingState,
                    FallingBlockEntity entity);
    }
}