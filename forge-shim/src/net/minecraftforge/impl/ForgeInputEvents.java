/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Bridges vanilla client keyboard / mouse / network events into Forge's shared event bus
 * ({@code MinecraftForge.EVENT_BUS}).
 *
 * <p>Glue code lives in the client-only mixins {@code ForgeKeyboardHandlerMixin} and
 * {@code ForgeMouseHandlerMixin}, plus {@code ClientPacketListenerMixin}. Handler failures are
 * logged but never propagated back into vanilla input processing.</p>
 */
public final class ForgeInputEvents {

    private ForgeInputEvents() {
    }

    private static boolean debug() {
        return Boolean.getBoolean("puzzle.debug.forge.input") || Boolean.getBoolean("puzzle.debug.events");
    }

    private static void report(String phase, Throwable failure) {
        System.out.println("[Puzzle] Forge input event " + phase + " bridge failed: " + failure);
        if (debug()) {
            failure.printStackTrace(System.out);
        }
    }

    /** Posts the non-cancellable {@link InputEvent.Key} fired for every key callback. */
    public static void postKey(int key, int scanCode, int action, int modifiers) {
        try {
            MinecraftForge.EVENT_BUS.post(new InputEvent.Key(key, scanCode, action, modifiers));
        } catch (Throwable failure) {
            report("InputEvent.Key", failure);
        }
    }

    /** @return {@code true} when the cancelable {@link InputEvent.MouseButton.Pre} was cancelled. */
    public static boolean mouseButtonPre(int button, int action, int modifiers) {
        try {
            return MinecraftForge.EVENT_BUS.post(
                    new InputEvent.MouseButton.Pre(button, action, modifiers));
        } catch (Throwable failure) {
            report("InputEvent.MouseButton.Pre", failure);
            return false;
        }
    }

    /** Posts the non-cancellable {@link InputEvent.MouseButton.Post}. */
    public static void mouseButtonPost(int button, int action, int modifiers) {
        try {
            MinecraftForge.EVENT_BUS.post(
                    new InputEvent.MouseButton.Post(button, action, modifiers));
        } catch (Throwable failure) {
            report("InputEvent.MouseButton.Post", failure);
        }
    }

    /** Posts {@link ClientPlayerNetworkEvent.LoggingIn} after the client player has initialized. */
    public static void playerLoggedIn(MultiPlayerGameMode gameMode, LocalPlayer player, Connection connection) {
        try {
            MinecraftForge.EVENT_BUS.post(
                    new ClientPlayerNetworkEvent.LoggingIn(gameMode, player, connection));
        } catch (Throwable failure) {
            report("ClientPlayerNetworkEvent.LoggingIn", failure);
        }
    }

    /** Posts {@link ClientPlayerNetworkEvent.LoggingOut}; any argument may be {@code null}. */
    public static void playerLoggedOut(MultiPlayerGameMode gameMode, LocalPlayer player, Connection connection) {
        try {
            MinecraftForge.EVENT_BUS.post(
                    new ClientPlayerNetworkEvent.LoggingOut(gameMode, player, connection));
        } catch (Throwable failure) {
            report("ClientPlayerNetworkEvent.LoggingOut", failure);
        }
    }

    /** Posts {@link ClientPlayerNetworkEvent.Clone} on respawn (reserved for the respawn hook). */
    public static void playerClone(MultiPlayerGameMode gameMode, LocalPlayer oldPlayer,
                                   LocalPlayer newPlayer, Connection connection) {
        try {
            MinecraftForge.EVENT_BUS.post(
                    new ClientPlayerNetworkEvent.Clone(gameMode, oldPlayer, newPlayer, connection));
        } catch (Throwable failure) {
            report("ClientPlayerNetworkEvent.Clone", failure);
        }
    }
}
