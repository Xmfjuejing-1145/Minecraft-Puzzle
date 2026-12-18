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
        ModContainer container = MODS.get(modId);
        return Optional.ofNullable(container);
    }

    public List<ModContainer> getMods() {
        return new ArrayList<>(MODS.values());
    }

    public boolean isLoaded(String modId) {
        return MODS.containsKey(modId) || "forge".equals(modId) || "minecraft".equals(modId);
    }

    public int size() {
        return MODS.size();
    }
}