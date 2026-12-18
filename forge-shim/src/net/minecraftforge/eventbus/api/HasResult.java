/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.eventbus.api;

/**
 * Marker for events that carry a tri-state {@link Event.Result}.
 *
 * <p>Forge 6.x decides "this event has a result" from the implemented interface (not from an
 * annotation): {@link Event#hasResult()} returns {@code true} only for instances of this type, so
 * {@code EventBus} can gate result-dependent dispatch. The getters/setters live on {@link Event}
 * so existing subclasses keep compiling.</p>
 */
public interface HasResult {

    Event.Result getResult();

    void setResult(Event.Result result);
}