/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.fabricmc.fabric.impl.lifecycle;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/** Called by the internal mixin; fans out to the Fabric lifecycle events. */
public final class FabricLifecycleHooks {

    private static volatile MinecraftServer startedServer;

    private FabricLifecycleHooks() {
    }

    public static void serverStarting(MinecraftServer server) {
        net.neoforged.impl.NeoForgeEvents.serverAboutToStart(server);
        net.minecraftforge.impl.ForgeEvents.serverAboutToStart(server);
        ServerLifecycleEvents.SERVER_STARTING.invoker().onServerStarting(server);
        net.neoforged.impl.NeoForgeEvents.serverStarting(server);
        net.minecraftforge.impl.ForgeEvents.serverStarting(server);
    }

    public static void serverStopping(MinecraftServer server) {
        ServerLifecycleEvents.SERVER_STOPPING.invoker().onServerStopping(server);
        net.neoforged.impl.NeoForgeEvents.serverStopping(server);
        net.minecraftforge.impl.ForgeEvents.serverStopping(server);
    }

    public static void serverStopped(MinecraftServer server) {
        startedServer = null;
        ServerLifecycleEvents.SERVER_STOPPED.invoker().onServerStopped(server);
        net.neoforged.impl.NeoForgeEvents.serverStopped(server);
        net.minecraftforge.impl.ForgeEvents.serverStopped(server);
    }

    public static void onTick(MinecraftServer server) {
        if (startedServer != server) {
            startedServer = server;
            ServerLifecycleEvents.SERVER_STARTED.invoker().onServerStarted(server);
            net.neoforged.impl.NeoForgeEvents.serverStarted(server);
            net.minecraftforge.impl.ForgeEvents.serverStarted(server);
        }
        ServerTickEvents.END_SERVER_TICK.invoker().onEndTick(server);
    }
}
