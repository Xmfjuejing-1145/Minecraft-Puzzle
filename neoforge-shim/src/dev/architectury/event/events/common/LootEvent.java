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
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.LootEvent} (fields and
 * nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()}: Forge
 * {@code LootTableLoadEvent} → {@link #MODIFY_LOOT_TABLE} (key built from
 * {@code Registries.LOOT_TABLE}, context backed by the loaded table, {@code builtin} passed as
 * {@code true} exactly like Architectury 13.0.8's Forge bridge).</p>
 */
public interface LootEvent {

    Event<ModifyLootTable> MODIFY_LOOT_TABLE = EventFactory.createLoop(ModifyLootTable.class);

    interface ModifyLootTable {
        void modifyLootTable(ResourceKey<LootTable> key, LootTableModificationContext context,
                             boolean builtin);
    }

    interface LootTableModificationContext {
        void addPool(LootPool.Builder pool);
    }
}