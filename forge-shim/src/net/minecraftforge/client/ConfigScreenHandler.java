/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.client;

import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.fml.IExtensionPoint;

/** Forge client config screen extension point (1.21.1 shape). */
public class ConfigScreenHandler {

    public ConfigScreenHandler() {
    }

    public record ConfigScreenFactory(BiFunction<Minecraft, Screen, Screen> screenFunction)
            implements IExtensionPoint<ConfigScreenFactory> {

        public ConfigScreenFactory(Function<Screen, Screen> screenFunction) {
            this((minecraft, screen) -> screenFunction.apply(screen));
        }
    }
}