/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.eventbus.api;

/**
 * Handler invoked when a listener throws while an event is dispatched (Forge 6.2.31 shape,
 * verified against {@code eventbus-6.2.31.jar} with {@code javap}).
 */
public interface IEventExceptionHandler {

    void handleException(IEventBus bus, Event event, IEventListener[] listeners, int index,
                         Throwable throwable);
}
