/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family.lifecycle;

import java.util.Objects;

/**
 * Lifecycle phase transition event posted on the <b>mod bus</b> by
 * {@link DualBus#advanceTo(LifecyclePhase)} after the phase has been advanced.
 *
 * <p>Not cancelable; handlers can read {@link #previous()} and {@link #current()} to drive
 * phase-specific work (for example flushing staged registrations during {@link LifecyclePhase#REGISTRY}).</p>
 */
public final class LifecyclePhaseEvent extends Event {

    private final LifecyclePhase previous;
    private final LifecyclePhase current;

    public LifecyclePhaseEvent(LifecyclePhase previous, LifecyclePhase current) {
        super(false);
        this.previous = Objects.requireNonNull(previous, "previous");
        this.current = Objects.requireNonNull(current, "current");
    }

    public LifecyclePhase previous() {
        return previous;
    }

    public LifecyclePhase current() {
        return current;
    }
}