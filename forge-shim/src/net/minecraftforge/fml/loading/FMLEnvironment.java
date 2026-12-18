/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml.loading;

import net.minecraftforge.api.distmarker.Dist;

/** Forge runtime environment constants. */
public class FMLEnvironment {

    public static final Dist dist = "client".equals(System.getProperty("puzzle.side"))
            ? Dist.CLIENT : Dist.DEDICATED_SERVER;
    public static final String naming = "mojmap";
    public static final boolean production = false;
    public static final boolean secureJarsEnabled = true;
}