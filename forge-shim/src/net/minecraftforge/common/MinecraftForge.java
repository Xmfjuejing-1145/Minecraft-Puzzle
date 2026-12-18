/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.common;

import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.IEventBus;

/** Forge's shared game event bus. */
public class MinecraftForge {

    public static final IEventBus EVENT_BUS = new EventBus();

    /** Factories registered through {@code registerConfigScreen}; kept for reflection by config UIs. */
    private static final java.util.List<Object> CONFIG_SCREENS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void initialize() {
    }

    /**
     * Forge mods call this from their constructor to plug a config screen factory into the mod
     * list. Puzzle has no Forge config screen host yet, so the factory is only recorded.
     * Signatures use wildcards so this common class never links client-only types on a server.
     */
    public static void registerConfigScreen(java.util.function.Function<?, ?> factory) {
        if (factory != null) {
            CONFIG_SCREENS.add(factory);
        }
    }

    public static void registerConfigScreen(java.util.function.BiFunction<?, ?, ?> factory) {
        if (factory != null) {
            CONFIG_SCREENS.add(factory);
        }
    }

    public static int configScreenCount() {
        return CONFIG_SCREENS.size();
    }
}