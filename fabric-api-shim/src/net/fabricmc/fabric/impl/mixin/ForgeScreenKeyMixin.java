/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.fabricmc.fabric.impl.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.impl.ForgeScreenEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Fires Forge's {@code ScreenEvent.KeyPressed} events around {@code Screen.keyPressed} (the same
 * method Forge patches). {@code KeyReleased} is inherited from {@code ContainerEventHandler}'s
 * default method and is wired in {@link ForgeContainerInputMixin}.
 *
 * <p>Following Forge semantics, the {@code Post} event only fires when the screen did not handle
 * the key itself, and cancelling {@code Post} makes the key count as handled.</p>
 */
@Mixin(Screen.class)
public abstract class ForgeScreenKeyMixin {

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void puzzle$forgeKeyPressedPre(int keyCode, int scanCode, int modifiers,
                                           CallbackInfoReturnable<Boolean> cir) {
        if (ForgeScreenEvents.keyPressedPre(this, keyCode, scanCode, modifiers)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", at = @At("RETURN"), cancellable = true)
    private void puzzle$forgeKeyPressedPost(int keyCode, int scanCode, int modifiers,
                                            CallbackInfoReturnable<Boolean> cir) {
        boolean handled = cir.getReturnValueZ();
        if (ForgeScreenEvents.keyPressedPost(this, keyCode, scanCode, modifiers, handled)) {
            cir.setReturnValue(true);
        }
    }
}