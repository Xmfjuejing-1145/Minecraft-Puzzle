/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml;

import java.util.function.BiPredicate;
import java.util.function.Supplier;

/** Extension points a mod can register on its container (e.g. display tests). */
public interface IExtensionPoint<T extends Record> {

    record DisplayTest(Supplier<String> suppliedVersion,
                       BiPredicate<String, Boolean> remoteVersionTest)
            implements IExtensionPoint<DisplayTest> {

        public static final String IGNORESERVERONLY = "OHNOES\uD83D\uDE31";

        public DisplayTest(String version, BiPredicate<String, Boolean> remoteVersionTest) {
            this(() -> version, remoteVersionTest);
        }

        public static final Supplier<DisplayTest> IGNORE_SERVER_VERSION =
                () -> new DisplayTest(() -> IGNORESERVERONLY, (remote, isServer) -> true);
        public static final Supplier<DisplayTest> IGNORE_ALL_VERSION =
                () -> new DisplayTest(() -> IGNORESERVERONLY, (remote, isServer) -> true);
    }
}