/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.fabricmc.fabric.impl.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraftforge.impl.ForgeInputEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires Forge's {@code InputEvent.MouseButton.Pre}/{@code Post} around
 * {@code MouseHandler#onPress}, matching the method Forge patches. Cancelling {@code Pre} skips
 * the vanilla mouse button handling.
 */
@Mixin(MouseHandler.class)
public abstract class ForgeMouseHandlerMixin {

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void puzzle$forgeMouseButtonPre(long window, int button, int action, int modifiers,
                                           CallbackInfo ci) {
        if (ForgeInputEvents.mouseButtonPre(button, action, modifiers)) {
            ci.cancel();
        }
    }

    @Inject(method = "onPress", at = @At("RETURN"))
    private void puzzle$forgeMouseButtonPost(long window, int button, int action, int modifiers,
                                            CallbackInfo ci) {
        ForgeInputEvents.mouseButtonPost(button, action, modifiers);
    }
}
