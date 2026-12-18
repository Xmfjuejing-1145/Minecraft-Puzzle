/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml.loading;

import java.nio.file.Path;
import net.minecraftforge.api.distmarker.Dist;

/** Minimal FMLLoader query surface used by mods for environment checks. */
public class FMLLoader {

    public static Dist getDist() {
        return FMLEnvironment.dist;
    }

    public static boolean isProduction() {
        return false;
    }

    public static boolean isSecureJarEnabled() {
        return true;
    }

    public static Path getGamePath() {
        return FMLPaths.GAMEDIR.get();
    }

    public static String getNaming() {
        return FMLEnvironment.naming;
    }

    public static String getLauncherInfo() {
        return "puzzle";
    }

    public static String launcherHandlerName() {
        return "puzzle";
    }
}