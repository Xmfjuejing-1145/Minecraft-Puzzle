/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.client.event;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Options;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

/** Fired on each mod bus during client setup so mods can register their key mappings. */
public class RegisterKeyMappingsEvent extends Event implements IModBusEvent {

    private final Options options;
    private final net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent delegate =
            new net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent();

    public RegisterKeyMappingsEvent(Options options) {
        this.options = options;
    }

    public void register(KeyMapping keyMapping) {
        if (keyMapping != null) {
            delegate.register(keyMapping);
            if (Boolean.getBoolean("puzzle.debug.events") || Boolean.getBoolean("puzzle.debug.forge")) {
                System.out.println("[Puzzle] forge key mapping registered: " + keyMapping.getName());
            }
        }
    }

    /** The options instance the mappings are added to (may be null in tests). */
    public Options getOptions() {
        return options;
    }
}