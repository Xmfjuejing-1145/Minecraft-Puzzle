/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

/** Minimal Forge ModList. Containers are registered when their mod class is instantiated. */
public final class ModList {

    private static final Map<String, ModContainer> MODS = new LinkedHashMap<>();

    private ModList() {
    }

    public static ModList get() {
        return new ModList();
    }

    public static ModContainer register(String modId) {
        return MODS.computeIfAbsent(modId, id -> new ModContainer(id, null));
    }

    public Optional<ModContainer> getModContainerById(String modId) {
        return Optional.ofNullable(MODS.get(modId));
    }

    /** First loaded mod whose constructed instance is an instance of {@code clazz}. */
    public <T> Optional<T> getModObjectById(String modId) {
        ModContainer container = MODS.get(modId);
        return container == null ? Optional.empty() : Optional.ofNullable(container.getMod()).map(o -> (T) o);
    }

    public Optional<ModContainer> getModContainerByObject(Object modObject) {
        if (modObject == null) {
            return Optional.empty();
        }
        for (ModContainer container : MODS.values()) {
            if (container.getMod() == modObject) {
                return Optional.of(container);
            }
        }
        return Optional.empty();
    }

    public List<ModContainer> getMods() {
        return new ArrayList<>(MODS.values());
    }

    public void forEachModContainer(BiConsumer<String, ModContainer> consumer) {
        for (Map.Entry<String, ModContainer> entry : MODS.entrySet()) {
            consumer.accept(entry.getKey(), entry.getValue());
        }
    }

    public void forEachModInOrder(Consumer<ModContainer> consumer) {
        for (ModContainer container : MODS.values()) {
            consumer.accept(container);
        }
    }

    public <T> Stream<T> applyForEachModContainer(Function<ModContainer, T> function) {
        List<T> results = new ArrayList<>();
        for (ModContainer container : MODS.values()) {
            results.add(function.apply(container));
        }
        return results.stream();
    }

    public boolean isLoaded(String modId) {
        return MODS.containsKey(modId) || "forge".equals(modId) || "minecraft".equals(modId);
    }

    public int size() {
        return MODS.size();
    }
}