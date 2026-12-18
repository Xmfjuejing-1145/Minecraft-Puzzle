/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.client.settings;

import net.minecraft.client.Minecraft;

/**
 * Built-in key conflict contexts (Forge 1.21.1 shape).
 */
public enum KeyConflictContext implements IKeyConflictContext {

    /**
     * Universal key bindings are used in every context and will conflict with any other context.
     * Key bindings are universal by default.
     */
    UNIVERSAL {
        @Override
        public boolean isActive() {
            return true;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return true;
        }
    },

    /**
     * Gui key bindings are only used when a {@link net.minecraft.client.gui.screens.Screen} is open.
     */
    GUI {
        @Override
        public boolean isActive() {
            return Minecraft.getInstance().screen != null;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return this == other;
        }
    },

    /**
     * In-game key bindings are only used when a
     * {@link net.minecraft.client.gui.screens.Screen} is not open.
     */
    IN_GAME {
        @Override
        public boolean isActive() {
            return !GUI.isActive();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return this == other;
        }
    }
}
