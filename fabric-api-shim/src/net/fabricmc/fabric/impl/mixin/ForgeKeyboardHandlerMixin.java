/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.fabricmc.fabric.impl.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraftforge.impl.ForgeInputEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires Forge's {@code InputEvent.Key} for every keyboard callback, matching the method Forge
 * patches on {@code KeyboardHandler#keyPress}. The event is not cancellable in Forge 1.21.1.
 */
@Mixin(KeyboardHandler.class)
public abstract class ForgeKeyboardHandlerMixin {

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void puzzle$forgeKeyEvent(long window, int key, int scanCode, int action, int modifiers,
                                      CallbackInfo ci) {
        ForgeInputEvents.postKey(key, scanCode, action, modifiers);
    }
}
