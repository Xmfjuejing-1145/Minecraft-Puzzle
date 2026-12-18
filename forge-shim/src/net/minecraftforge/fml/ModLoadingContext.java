/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml;

/** Minimal Forge ModLoadingContext: tracks the container being constructed on this thread. */
public class ModLoadingContext {

    private static final ThreadLocal<ModContainer> ACTIVE = new ThreadLocal<>();

    private final ModContainer container;

    public ModLoadingContext(ModContainer container) {
        this.container = container;
    }

    public static ModLoadingContext get() {
        ModContainer active = ACTIVE.get();
        return new ModLoadingContext(active);
    }

    public static void setActiveContainer(ModContainer container) {
        if (container == null) {
            ACTIVE.remove();
        } else {
            ACTIVE.set(container);
        }
    }

    public ModContainer getContainer() {
        return container;
    }
}