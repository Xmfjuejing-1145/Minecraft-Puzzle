/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.config.IConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Runtime registry for Forge {@code ForgeConfigSpec}s.
 *
 * <p>{@code ModLoadingContext.registerConfig} records every spec here. Before
 * {@code FMLCommonSetupEvent} the lifecycle driver calls {@link #loadAll()} (or {@link #loadFor}
 * for mods constructed late, e.g. client-only mods built during {@code Minecraft.<init>}): each
 * config is loaded from {@code config/<fileName>} through NightConfig, corrected/validated by the
 * spec, attached to the spec via {@code acceptConfig}, saved back to disk, and finally announced
 * with a {@link ModConfigEvent.Loading} on the owning mod's event bus.</p>
 */
public final class ForgeConfigRegistry {

    private static final class Entry {
        final String modId;
        final ModConfig.Type type;
        final IConfigSpec<?> spec;
        final String fileName;
        final ModConfig modConfig;
        boolean loaded;

        Entry(String modId, ModConfig.Type type, IConfigSpec<?> spec, String fileName) {
            this.modId = modId;
            this.type = type;
            this.spec = spec;
            this.fileName = fileName;
            this.modConfig = new ModConfig(type, modId, fileName);
        }
    }

    private static final Map<String, List<Entry>> BY_MOD = new LinkedHashMap<>();
    private static boolean lifecycleReached;

    private ForgeConfigRegistry() {
    }

    /** Records a config registration; loads it immediately if the lifecycle already ran. */
    public static synchronized void register(String modId, ModConfig.Type type,
                                             IConfigSpec<?> spec, String fileName) {
        if (spec == null) {
            return;
        }
        if (modId == null || modId.isBlank()) {
            modId = "minecraft";
        }
        if (type == null) {
            type = ModConfig.Type.COMMON;
        }
        String extension = type.extension();
        String name = fileName == null || fileName.isBlank()
                ? modId + "-" + extension + ".toml"
                : fileName;
        if (!name.toLowerCase(Locale.ROOT).endsWith(".toml")) {
            name = name + ".toml";
        }
        List<Entry> entries = BY_MOD.computeIfAbsent(modId, k -> new ArrayList<>());
        for (Entry existing : entries) {
            if (existing.type == type && existing.fileName.equals(name)) {
                return;
            }
        }
        Entry entry = new Entry(modId, type, spec, name);
        entries.add(entry);
        if (Boolean.getBoolean("puzzle.debug.events") || Boolean.getBoolean("puzzle.debug.forge")) {
            System.out.println("[Puzzle] registered Forge config " + name + " (" + type + ") for " + modId);
        }
        if (lifecycleReached) {
            loadEntry(entry);
        }
    }

    /** Loads every registered config (called once before FMLCommonSetupEvent). */
    public static synchronized void loadAll() {
        lifecycleReached = true;
        for (List<Entry> entries : BY_MOD.values()) {
            for (Entry entry : entries) {
                loadEntry(entry);
            }
        }
    }

    /** Loads any not-yet-loaded configs registered by {@code container}'s mod (late containers). */
    public static synchronized void loadFor(ModContainer container) {
        if (container == null) {
            return;
        }
        List<Entry> entries = BY_MOD.get(container.getModId());
        if (entries == null) {
            return;
        }
        for (Entry entry : entries) {
            loadEntry(entry);
        }
    }

    private static boolean loadEntry(Entry entry) {
        if (entry.loaded) {
            return true;
        }
        entry.loaded = true;
        boolean clientSide = "client".equals(System.getProperty("puzzle.side"));
        // Forge never loads CLIENT configs on a dedicated server.
        if (entry.type == ModConfig.Type.CLIENT && !clientSide) {
            return false;
        }
        Path file = FMLPaths.CONFIGDIR.get().resolve(entry.fileName);
        CommentedFileConfig fileConfig = null;
        CommentedConfig config;
        try {
            Files.createDirectories(file.getParent());
            fileConfig = CommentedFileConfig.builder(file).preserveInsertionOrder().sync().build();
            if (Files.exists(file)) {
                fileConfig.load();
            }
            config = fileConfig;
        } catch (Throwable failure) {
            System.err.println("[Puzzle] failed to read Forge config " + file + ": " + failure);
            config = CommentedConfig.inMemory();
            fileConfig = null;
        }
        int corrections = 0;
        try {
            corrections = entry.spec.correct(config);
            entry.spec.acceptConfig(config);
            entry.spec.afterReload();
        } catch (Throwable failure) {
            System.err.println("[Puzzle] failed to apply Forge config " + entry.fileName
                    + " for " + entry.modId + ": " + failure);
            try {
                entry.spec.acceptConfig(config);
                entry.spec.afterReload();
            } catch (Throwable ignored) {
            }
        }
        if (fileConfig != null) {
            try {
                fileConfig.save();
            } catch (Throwable failure) {
                System.err.println("[Puzzle] failed to save Forge config " + file + ": " + failure);
            }
        }
        System.out.println("[Puzzle] loaded Forge config " + entry.fileName + " for " + entry.modId
                + " (" + entry.type + ", corrections=" + corrections + ")");
        postLoading(entry);
        return true;
    }

    private static void postLoading(Entry entry) {
        IEventBus bus = null;
        try {
            bus = ModList.get().getModContainerById(entry.modId)
                    .map(ModContainer::getEventBus)
                    .orElse(null);
        } catch (Throwable ignored) {
        }
        if (bus == null) {
            return;
        }
        try {
            bus.post(new ModConfigEvent.Loading(entry.modConfig));
        } catch (Throwable failure) {
            System.err.println("[Puzzle] ModConfigEvent.Loading failed for " + entry.modId
                    + ": " + failure);
        }
    }
}