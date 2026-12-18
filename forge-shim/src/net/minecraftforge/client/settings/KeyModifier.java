/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.client.settings;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * Key modifier (Forge 1.21.1 shape). The declaration order is part of the API: enum ordinals
 * match the reference Forge enum ({@code CONTROL=0, SHIFT=1, ALT=2, NONE=3}), so mods that
 * compiled switch tables against Forge keep working.
 *
 * <p>GLFW key codes are inlined as literals so the shim does not take a hard compile-time
 * dependency on the lwjgl-glfw jar: 340/344 = left/right shift, 341/345 = left/right control,
 * 342/346 = left/right alt, 343/347 = left/right super.</p>
 */
public enum KeyModifier {

    CONTROL {
        @Override
        public boolean matches(InputConstants.Key key) {
            int keyCode = key.getValue();
            if (Minecraft.ON_OSX) {
                // GLFW_KEY_LEFT_SUPER / GLFW_KEY_RIGHT_SUPER
                return keyCode == 343 || keyCode == 347;
            }
            // GLFW_KEY_LEFT_CONTROL / GLFW_KEY_RIGHT_CONTROL
            return keyCode == 341 || keyCode == 345;
        }

        @Override
        public boolean isActive(IKeyConflictContext conflictContext) {
            return Screen.hasControlDown();
        }

        @Override
        public Component getCombinedName(InputConstants.Key key, Supplier<Component> defaultLogic) {
            String localizationFormatKey = Minecraft.ON_OSX
                    ? "forge.controlsgui.control.mac" : "forge.controlsgui.control";
            return Component.translatable(localizationFormatKey, defaultLogic.get());
        }
    },

    SHIFT {
        @Override
        public boolean matches(InputConstants.Key key) {
            int keyCode = key.getValue();
            // GLFW_KEY_LEFT_SHIFT / GLFW_KEY_RIGHT_SHIFT
            return keyCode == 340 || keyCode == 344;
        }

        @Override
        public boolean isActive(IKeyConflictContext conflictContext) {
            return Screen.hasShiftDown();
        }

        @Override
        public Component getCombinedName(InputConstants.Key key, Supplier<Component> defaultLogic) {
            return Component.translatable("forge.controlsgui.shift", defaultLogic.get());
        }
    },

    ALT {
        @Override
        public boolean matches(InputConstants.Key key) {
            int keyCode = key.getValue();
            // GLFW_KEY_LEFT_ALT / GLFW_KEY_RIGHT_ALT
            return keyCode == 342 || keyCode == 346;
        }

        @Override
        public boolean isActive(IKeyConflictContext conflictContext) {
            return Screen.hasAltDown();
        }

        @Override
        public Component getCombinedName(InputConstants.Key keyCode, Supplier<Component> defaultLogic) {
            return Component.translatable("forge.controlsgui.alt", defaultLogic.get());
        }
    },

    NONE {
        @Override
        public boolean matches(InputConstants.Key key) {
            return false;
        }

        @Override
        public boolean isActive(IKeyConflictContext conflictContext) {
            if (conflictContext != null && !conflictContext.conflicts(KeyConflictContext.IN_GAME)) {
                for (KeyModifier keyModifier : VALUES) {
                    if (keyModifier.isActive(conflictContext)) {
                        return false;
                    }
                }
            }
            return true;
        }

        @Override
        public Component getCombinedName(InputConstants.Key key, Supplier<Component> defaultLogic) {
            return defaultLogic.get();
        }
    };

    private static final KeyModifier[] VALUES = {SHIFT, CONTROL, ALT};
    private static final List<KeyModifier> VALUES_LIST = List.of(SHIFT, CONTROL, ALT);
    private static final List<KeyModifier> ALL = List.of(SHIFT, CONTROL, ALT, NONE);

    public static final List<KeyModifier> getValues(boolean includeNone) {
        return includeNone ? ALL : VALUES_LIST;
    }

    public static KeyModifier getModifier(InputConstants.Key key) {
        for (KeyModifier modifier : VALUES) {
            if (modifier.matches(key)) {
                return modifier;
            }
        }
        return null;
    }

    public static boolean isKeyCodeModifier(InputConstants.Key key) {
        for (KeyModifier keyModifier : VALUES) {
            if (keyModifier.matches(key)) {
                return true;
            }
        }
        return false;
    }

    public static KeyModifier valueFromString(String stringValue) {
        try {
            return valueOf(stringValue);
        } catch (NullPointerException | IllegalArgumentException ignored) {
            return NONE;
        }
    }

    public abstract boolean matches(InputConstants.Key key);

    public abstract boolean isActive(IKeyConflictContext conflictContext);

    public abstract Component getCombinedName(InputConstants.Key key, Supplier<Component> defaultLogic);
}
