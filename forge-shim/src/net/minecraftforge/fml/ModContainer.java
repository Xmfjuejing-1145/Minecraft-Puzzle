/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml;

import net.minecraftforge.eventbus.api.IEventBus;

/** Minimal Forge mod container: mod id + its own event bus. */
public class ModContainer {

    private final String modId;
    private IEventBus eventBus;

    public ModContainer(String modId, IEventBus eventBus) {
        this.modId = modId;
        this.eventBus = eventBus;
    }

    public String getModId() {
        return modId;
    }

    public IEventBus getEventBus() {
        return eventBus;
    }

    public void setEventBus(IEventBus eventBus) {
        this.eventBus = eventBus;
    }
}