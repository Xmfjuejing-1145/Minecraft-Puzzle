/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.fabricmc.fabric.impl.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraftforge.impl.ForgeClientEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fires Forge's {@code CustomizeGuiOverlayEvent.Chat} around {@link ChatComponent#render}.
 *
 * <p>HEAD posts the event and, when a listener moved the overlay, pushes a translated pose; RETURN
 * pops that pose. With no listener registered the helpers return without touching the pose, so the
 * render offset stays zero and vanilla behaviour is unchanged.</p>
 */
@Mixin(ChatComponent.class)
public abstract class ForgeChatComponentMixin {

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V", at = @At("HEAD"))
    private void puzzle$chatRenderHead(GuiGraphics graphics, int mouseX, int mouseY, int partialTick,
            boolean force, CallbackInfo ci) {
        ForgeClientEvents.onChatRenderStart((ChatComponent) (Object) this, graphics, partialTick);
    }

    @Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V", at = @At("RETURN"))
    private void puzzle$chatRenderEnd(GuiGraphics graphics, int mouseX, int mouseY, int partialTick,
            boolean force, CallbackInfo ci) {
        ForgeClientEvents.onChatRenderEnd(graphics);
    }
}
