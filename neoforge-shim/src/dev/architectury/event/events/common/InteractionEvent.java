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

import dev.architectury.event.CompoundEventResult;
import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.InteractionEvent} (fields
 * and nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()} from the forge-shim
 * {@code PlayerInteractEvent} family:</p>
 * <ul>
 *   <li>{@link #LEFT_CLICK_BLOCK} ← {@code LeftClickBlock} with action {@code START} only
 *       (interrupting result cancels, sets the vanilla cancellation result and writes
 *       {@code useBlock}/{@code useItem} from the result value).</li>
 *   <li>{@link #RIGHT_CLICK_BLOCK} ← {@code RightClickBlock} (interrupting result cancels, sets
 *       cancellation result, forces {@code useBlock}/{@code useItem} to {@code DENY}).</li>
 *   <li>{@link #RIGHT_CLICK_ITEM} ← {@code RightClickItem} (a present compound result cancels and
 *       carries the {@link ItemStack} cancellation result).</li>
 *   <li>{@link #INTERACT_ENTITY} ← {@code EntityInteract} (interrupting result cancels and sets
 *       the cancellation result).</li>
 *   <li>{@link #CLIENT_LEFT_CLICK_AIR} / {@link #CLIENT_RIGHT_CLICK_AIR} ← Forge
 *       {@code LeftClickEmpty} / {@code RightClickEmpty}.</li>
 *   <li>{@link #FARMLAND_TRAMPLE} — declared for API parity; the forge-shim has no
 *       {@code FarmlandTrampleEvent} trigger yet (recorded residual).</li>
 * </ul>
 */
public interface InteractionEvent {

    Event<LeftClickBlock> LEFT_CLICK_BLOCK = EventFactory.createEventResult(LeftClickBlock.class);

    Event<RightClickBlock> RIGHT_CLICK_BLOCK = EventFactory.createEventResult(RightClickBlock.class);

    Event<RightClickItem> RIGHT_CLICK_ITEM = EventFactory.createCompoundEventResult(RightClickItem.class);

    Event<ClientLeftClickAir> CLIENT_LEFT_CLICK_AIR = EventFactory.createLoop(ClientLeftClickAir.class);

    Event<ClientRightClickAir> CLIENT_RIGHT_CLICK_AIR = EventFactory.createLoop(ClientRightClickAir.class);

    Event<InteractEntity> INTERACT_ENTITY = EventFactory.createEventResult(InteractEntity.class);

    Event<FarmlandTrample> FARMLAND_TRAMPLE = EventFactory.createEventResult(FarmlandTrample.class);

    interface LeftClickBlock {
        EventResult click(Player player, InteractionHand hand, BlockPos pos, Direction direction);
    }

    interface RightClickBlock {
        EventResult click(Player player, InteractionHand hand, BlockPos pos, Direction direction);
    }

    interface RightClickItem {
        CompoundEventResult<ItemStack> click(Player player, InteractionHand hand);
    }

    interface ClientLeftClickAir {
        void click(Player player, InteractionHand hand);
    }

    interface ClientRightClickAir {
        void click(Player player, InteractionHand hand);
    }

    interface InteractEntity {
        EventResult interact(Player player, Entity entity, InteractionHand hand);
    }

    interface FarmlandTrample {
        EventResult trample(Level level, BlockPos pos, BlockState state, float fallDistance,
                            Entity entity);
    }
}