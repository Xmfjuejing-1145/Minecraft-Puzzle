/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.fabricmc.fabric.impl.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.impl.ForgeClientEvents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Consumer;

/**
 * Fires Forge's {@code ScreenEvent.Init.Pre} / {@code ScreenEvent.Init.Post} around
 * {@link Screen#init(Minecraft, int, int)}.
 *
 * <p>{@code Screen.rebuildWidgets()} also routes through this entry point, matching Forge's
 * behaviour. The listener list exposed to the event is the screen's {@code children} list; add /
 * remove consumers operate on that same list.</p>
 */
@Mixin(Screen.class)
public abstract class ForgeScreenInitMixin {

    @Shadow
    @Final
    private List<GuiEventListener> children;

    @Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At("HEAD"))
    private void puzzle$screenInitPre(Minecraft minecraft, int width, int height, CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        Consumer<GuiEventListener> add = this.children::add;
        Consumer<GuiEventListener> remove = this.children::remove;
        ForgeClientEvents.screenInitPre(screen, this.children, add, remove);
    }

    @Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At("RETURN"))
    private void puzzle$screenInitPost(Minecraft minecraft, int width, int height, CallbackInfo ci) {
        Screen screen = (Screen) (Object) this;
        Consumer<GuiEventListener> add = this.children::add;
        Consumer<GuiEventListener> remove = this.children::remove;
        ForgeClientEvents.screenInitPost(screen, this.children, add, remove);
    }
}
