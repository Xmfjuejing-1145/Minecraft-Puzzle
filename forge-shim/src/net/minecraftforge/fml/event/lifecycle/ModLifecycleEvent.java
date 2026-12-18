/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml.event.lifecycle;

import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.event.IModBusEvent;

/** Base class of Forge mod lifecycle events. */
public class ModLifecycleEvent extends Event implements IModBusEvent {

    private final ModContainer container;

    public ModLifecycleEvent(ModContainer container) {
        this.container = container;
    }

    public final String description() {
        String name = getClass().getSimpleName();
        return name + ": " + (container == null ? "?" : container.getModId());
    }

    public java.util.stream.Stream<Object> getIMCStream() {
        return java.util.stream.Stream.empty();
    }

    public java.util.stream.Stream<Object> getIMCStream(java.util.function.Predicate<String> modId) {
        return java.util.stream.Stream.empty();
    }

    ModContainer getContainer() {
        return container;
    }

    @Override
    public String toString() {
        return description();
    }
}