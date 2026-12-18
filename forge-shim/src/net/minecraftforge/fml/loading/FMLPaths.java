/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml.loading;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Standard game directories exposed by FML (backed by {@code -Dpuzzle.gameDir}). */
public enum FMLPaths {
    GAMEDIR(""),
    MODSDIR("mods"),
    CONFIGDIR("config"),
    FMLCONFIG("config/fml.toml");

    private final String relative;

    FMLPaths(String relative) {
        this.relative = relative;
    }

    public Path relative() {
        return Path.of(relative);
    }

    public Path get() {
        Path gameDir = gameDir();
        Path resolved = relative.isEmpty() ? gameDir : gameDir.resolve(relative);
        if (this != FMLCONFIG) {
            try {
                Files.createDirectories(resolved);
            } catch (IOException ignored) {
            }
        }
        return resolved;
    }

    public static Path getOrCreateGameRelativePath(Path path) {
        Path resolved = gameDir().resolve(path);
        try {
            Files.createDirectories(resolved);
        } catch (IOException ignored) {
        }
        return resolved;
    }

    private static Path gameDir() {
        String configured = System.getProperty("puzzle.gameDir");
        if (configured == null || configured.isBlank()) {
            configured = ".";
        }
        return Path.of(configured).toAbsolutePath().normalize();
    }
}