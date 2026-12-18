/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.eventbus.api;

import net.minecraftforge.eventbus.EventBus;

import java.util.EnumSet;

/**
 * Builder for mod event buses (Forge 6.2.31 shape, verified against {@code eventbus-6.2.31.jar}
 * with {@code javap}). Phase tracking, type checks on dispatch and the mod launcher integration are
 * accepted for API compatibility but are not enforced by the Puzzle synchronous bus.
 */
public interface BusBuilder {

    static BusBuilder builder() {
        return new Impl();
    }

    /** Alias for {@link #builder()} (common Forge modder entry point). */
    static BusBuilder create() {
        return builder();
    }

    BusBuilder setTrackPhases(boolean trackPhases);

    default BusBuilder setPhasesToTrack(EnumSet<EventPriority> phases) {
        return this;
    }

    default BusBuilder setPhasesToTrack(EventPriority... phases) {
        return this;
    }

    default BusBuilder setPhasesToTrack(EventPriority phase) {
        return this;
    }

    BusBuilder setExceptionHandler(IEventExceptionHandler exceptionHandler);

    /** Re-install the bus's own default exception handler (no-op: the default is always active). */
    BusBuilder installDefaultExceptionHandler();

    BusBuilder startShutdown();

    BusBuilder checkTypesOnDispatch();

    BusBuilder markerType(Class<?> markerType);

    BusBuilder useModLauncher();

    /** Accepted for API compatibility; the Puzzle bus uses the caller's class loader. */
    BusBuilder classLoader(ClassLoader classLoader);

    IEventBus build();

    final class Impl implements BusBuilder {
        private IEventExceptionHandler exceptionHandler;
        private Class<?> markerType;

        @Override
        public BusBuilder setTrackPhases(boolean trackPhases) {
            return this;
        }

        @Override
        public BusBuilder setExceptionHandler(IEventExceptionHandler exceptionHandler) {
            this.exceptionHandler = exceptionHandler;
            return this;
        }

        @Override
        public BusBuilder installDefaultExceptionHandler() {
            this.exceptionHandler = null;
            return this;
        }

        @Override
        public BusBuilder startShutdown() {
            return this;
        }

        @Override
        public BusBuilder checkTypesOnDispatch() {
            return this;
        }

        @Override
        public BusBuilder markerType(Class<?> markerType) {
            this.markerType = markerType;
            return this;
        }

        @Override
        public BusBuilder useModLauncher() {
            return this;
        }

        @Override
        public BusBuilder classLoader(ClassLoader classLoader) {
            return this;
        }

        @Override
        public IEventBus build() {
            EventBus bus = new EventBus();
            if (exceptionHandler != null) {
                bus.setExceptionHandler(exceptionHandler);
            }
            return bus;
        }
    }
}
