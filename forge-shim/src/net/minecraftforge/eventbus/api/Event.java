/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.eventbus.api;

/** Base class of every Forge event (API-compatible subset of Forge 1.21.1). */
public class Event {

    private boolean isCanceled;
    private Result result;
    private EventPriority phase = EventPriority.NORMAL;

    private static final ClassValue<Boolean> CANCELABLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return type.isAnnotationPresent(Cancelable.class);
        }
    };

    public boolean isCancelable() {
        return CANCELABLE.get(getClass());
    }

    public boolean isCanceled() {
        return isCancelable() && isCanceled;
    }

    public void setCanceled(boolean canceled) {
        if (isCancelable()) {
            isCanceled = canceled;
        }
    }

    public void cancel() {
        setCanceled(true);
    }

    public boolean hasResult() {
        return result != null;
    }

    public Result getResult() {
        return result;
    }

    public void setResult(Result result) {
        this.result = result;
    }

    public EventPriority getPhase() {
        return phase;
    }

    public void setPhase(EventPriority phase) {
        this.phase = phase;
    }

    public enum Result {
        DENY,
        DEFAULT,
        ALLOW;

        public boolean isDefault() {
            return this == DEFAULT;
        }

        public boolean isDenied() {
            return this == DENY;
        }

        public boolean isAllowed() {
            return this == ALLOW;
        }
    }
}