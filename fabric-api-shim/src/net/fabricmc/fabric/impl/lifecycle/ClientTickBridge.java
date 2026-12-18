/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.fabricmc.fabric.impl.lifecycle;

/**
 * Client tick bridge: forwards the vanilla {@code Minecraft.tick()} entry/exit patched by
 * {@code dev.puzzle.compat.TickEventsCompat} to both the NeoForge and the Forge tick events.
 */
public final class ClientTickBridge {

    private ClientTickBridge() {
    }

    public static void preClientTick() {
        net.neoforged.neoforge.event.tick.TickEventBridge.preClientTick();
        net.minecraftforge.impl.ForgeEvents.clientTickPre();
    }

    public static void postClientTick() {
        net.neoforged.neoforge.event.tick.TickEventBridge.postClientTick();
        net.minecraftforge.impl.ForgeEvents.clientTickPost();
    }
}