/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.common;

/**
 * 形状桩 (shape stub) for Forge's built-in {@code ForgeMod} mod class.
 *
 * <p>Real Forge 1.21.1 registers built-in fluid types, attributes, loot condition types, recipe
 * serializers and holder-set types here through {@code DeferredRegister}, and exposes the singleton
 * via {@link #getInstance()}. Puzzle does not mirror that registry bootstrap: the members below
 * exist only so references compile. The accessors return {@code null} / a static placeholder and are
 * <em>not</em> bridged to any live registry.</p>
 */
public final class ForgeMod {

    /** Built-in Forge mod id. */
    public static final String MODID = "forge";

    private static final ForgeMod INSTANCE = new ForgeMod();

    private ForgeMod() {
    }

    /** Shape stub: real Forge returns the singleton mod instance; a static placeholder is kept. */
    public static ForgeMod getInstance() {
        return INSTANCE;
    }

    /**
     * Shape stub: real Forge exposes the built-in fluid type registry through this accessor.
     * Not bridged in Puzzle; always {@code null}.
     */
    public static Object getFluidTypeRegistry() {
        return null;
    }
}
