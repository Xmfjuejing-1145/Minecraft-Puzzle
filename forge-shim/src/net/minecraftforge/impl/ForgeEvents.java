/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;

/** Bridges Puzzle lifecycle hooks into Forge's shared game event bus. */
public final class ForgeEvents {

    private ForgeEvents() {
    }

    public static void serverAboutToStart(Object server) {
        MinecraftForge.EVENT_BUS.post(new ServerAboutToStartEvent(
                (net.minecraft.server.MinecraftServer) server));
    }

    public static void serverStarting(Object server) {
        MinecraftForge.EVENT_BUS.post(new ServerStartingEvent(
                (net.minecraft.server.MinecraftServer) server));
    }

    public static void serverStarted(Object server) {
        MinecraftForge.EVENT_BUS.post(new ServerStartedEvent(
                (net.minecraft.server.MinecraftServer) server));
    }

    public static void serverStopping(Object server) {
        MinecraftForge.EVENT_BUS.post(new ServerStoppingEvent(
                (net.minecraft.server.MinecraftServer) server));
    }

    public static void serverStopped(Object server) {
        MinecraftForge.EVENT_BUS.post(new ServerStoppedEvent(
                (net.minecraft.server.MinecraftServer) server));
    }

    public static void clientTickPre() {
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.TickEvent.ClientTickEvent.Pre());
    }

    public static void clientTickPost() {
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.TickEvent.ClientTickEvent.Post());
    }
}