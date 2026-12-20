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
package dev.architectury.event.forge;

import dev.architectury.event.events.common.LootEvent;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * Architectury 13.0.8 {@code dev.architectury.event.forge.LootTableModificationContextImpl}
 * (ported from the upstream bytecode): appends a built {@link LootPool} to the private
 * {@code LootTable.pools} list.
 *
 * <p>Upstream reflects {@code pools} and calls {@code add} directly. In 1.21.1 the list is often an
 * immutable {@code ImmutableList}, so when {@code add} throws
 * {@link UnsupportedOperationException} this implementation copies the pools, appends the new
 * pool, and writes the copy back through the same field.</p>
 */
public final class LootTableModificationContextImpl implements LootEvent.LootTableModificationContext {

    private static final String POOLS_FIELD = "pools";

    private final LootTable table;

    public LootTableModificationContextImpl(LootTable table) {
        this.table = table;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addPool(LootPool.Builder pool) {
        if (table == null) {
            throw new IllegalStateException("no loot table attached to the modification context");
        }
        Field field = poolsField();
        try {
            Object current = field.get(table);
            if (!(current instanceof List<?>)) {
                throw new IllegalStateException("LootTable.pools is not a List: " + current);
            }
            List<LootPool> pools = (List<LootPool>) current;
            LootPool built = pool.build();
            try {
                pools.add(built);
            } catch (UnsupportedOperationException immutable) {
                List<LootPool> copy = new ArrayList<>(pools);
                copy.add(built);
                field.set(table, copy);
            }
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("cannot modify LootTable.pools", failure);
        }
    }

    private static Field poolsField() {
        try {
            Field field = LootTable.class.getDeclaredField(POOLS_FIELD);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("LootTable.pools field is missing", failure);
        }
    }
}