/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.event.server;

import net.minecraft.server.MinecraftServer;

public class ServerAboutToStartEvent extends ServerLifecycleEvent {
    public ServerAboutToStartEvent(MinecraftServer server) {
        super(server);
    }
}