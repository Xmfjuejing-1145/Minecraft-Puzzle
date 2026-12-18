/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.eventbus.api;

/** Event parameterised on the type it is about (e.g. {@code RegisterCapabilitiesEvent}). */
public abstract class GenericEvent<T> extends Event {

    private final Class<T> type;

    protected GenericEvent(Class<T> type) {
        this.type = type;
    }

    public Class<T> getGenericType() {
        return type;
    }
}