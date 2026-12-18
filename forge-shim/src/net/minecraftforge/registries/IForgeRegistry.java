/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.registries;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** API-compatible subset of Forge's {@code IForgeRegistry}, backed by a vanilla registry. */
public interface IForgeRegistry<V> extends Iterable<V> {

    ResourceKey<Registry<V>> getRegistryKey();

    ResourceLocation getRegistryName();

    void register(String key, V value);

    void register(ResourceLocation key, V value);

    boolean containsKey(ResourceLocation key);

    boolean containsValue(V value);

    V getValue(ResourceLocation key);

    default V getValue(ResourceKey<V> key) {
        return getValue(key.location());
    }

    ResourceLocation getKey(V value);

    Set<ResourceLocation> getKeys();

    Collection<V> getValues();

    Set<Map.Entry<ResourceKey<V>, V>> getEntries();

    @Override
    default Iterator<V> iterator() {
        return getValues().iterator();
    }
}