/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.compat;

/**
 * Runs mod initialisation and flushes deferred registrations right before {@code bootStrap} returns.
 *
 * <p>The shim classes ({@code net.neoforged.*}, {@code net.fabricmc.fabric.*}) are loaded child-first
 * by the game class loader, so their static registration queues live there — not in the parent loader
 * that loaded this bridge. Flushing must therefore target the game loader's class instances, otherwise
 * the queues are simply empty (the mods queued into a different copy).</p>
 */
public final class RegistryBootstrapBridge {

    private static volatile ClassLoader gameLoader;

    private RegistryBootstrapBridge() {
    }

    /** Captured by {@link RegistryBootstrapCompat} while patching {@code BuiltInRegistries}. */
    public static void setGameLoader(ClassLoader loader) {
        gameLoader = loader;
    }

    /** Called at the head of {@code BuiltInRegistries.bootStrap()}, before vanilla registers entries
     *  (and initialises structure/biome codecs that capture enum codecs). */
    public static void onBootStrapStart() {
        try {
            dev.puzzle.boot.ModBootstrap.runEnumExtensionsIfPending();
        } catch (Throwable failure) {
            System.out.println("[Puzzle] early enum extension failed: " + failure);
        }
    }

    public static void onBootStrapEnd() {
        ClassLoader game = gameLoader != null ? gameLoader : Thread.currentThread().getContextClassLoader();
        try {
            dev.puzzle.boot.ModBootstrap.runIfPending();
        } catch (Throwable failure) {
            System.out.println("[Puzzle] mod initialisation failed: " + failure);
        }
        invokeFlush(game, "net.fabricmc.fabric.impl.registry.EarlyRegistryQueue", "early registry");
        invokeStatic(game, "net.neoforged.neoforge.registries.NewRegistryDriver", "fire", "new registries");
        invokeStatic(game, "net.neoforged.neoforge.registries.RegisterEventDriver", "fire", "register event");
        invokeStatic(game, "net.minecraftforge.impl.ForgeRegisterEventDriver", "fire", "forge register event");
        try {
            dev.puzzle.compat.ArgumentTypeCompat.repair();
        } catch (Throwable failure) {
            System.out.println("[Puzzle] command argument type repair failed: " + failure);
        }
        invokeFlush(game, "net.neoforged.neoforge.registries.DeferredRegister", "deferred registry");
        invokeStatic(game, "net.neoforged.fml.event.lifecycle.LifecycleEventDriver", "fire", "lifecycle events");
        invokeStatic(game, "net.minecraftforge.fml.event.lifecycle.ForgeLifecycleDriver", "fire", "forge lifecycle events");
        invokeFlush(game, "net.neoforged.neoforge.registries.DeferredRegister", "deferred registry");
    }

    private static void invokeFlush(ClassLoader game, String className, String label) {
        invokeStatic(game, className, "flushAll", label);
    }

    private static void invokeStatic(ClassLoader game, String className, String method, String label) {
        if (game == null) {
            return;
        }
        try {
            Class<?> type = Class.forName(className, true, game);
            type.getMethod(method).invoke(null);
        } catch (Throwable failure) {
            // During a forced shutdown the game class loader may already be closing; still worth a line.
            Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
            System.out.println("[Puzzle] " + label + " flush failed: " + cause);
        }
    }
}
