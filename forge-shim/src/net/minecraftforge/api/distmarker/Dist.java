/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.api.distmarker;

/** Forge's side marker ({@code CLIENT} / {@code DEDICATED_SERVER}), API-compatible subset. */
public enum Dist {
    CLIENT,
    DEDICATED_SERVER;

    public boolean isDedicatedServer() {
        return this == DEDICATED_SERVER;
    }

    public boolean isClient() {
        return this == CLIENT;
    }
}