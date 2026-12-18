/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.eventbus.api;

import java.util.function.Consumer;

/** Forge 6.x {@code IEventBus} surface. */
public interface IEventBus {

    void register(Object target);

    <T extends Event> void addListener(Consumer<T> consumer);

    <T extends Event> void addListener(EventPriority priority, Consumer<T> consumer);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled, Consumer<T> consumer);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled, Class<T> eventType,
                                       Consumer<T> consumer);

    <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                     Consumer<T> consumer);

    <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                     EventPriority priority, Consumer<T> consumer);

    <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                     EventPriority priority, boolean receiveCancelled,
                                                                     Consumer<T> consumer);

    <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                     EventPriority priority, boolean receiveCancelled,
                                                                     Class<T> eventType, Consumer<T> consumer);

    void unregister(Object target);

    boolean post(Event event);

    boolean post(Event event, IEventBusInvokeDispatcher dispatcher);

    default <T extends Event> T fire(T event) {
        post(event);
        return event;
    }

    default <T extends Event> T fire(T event, IEventBusInvokeDispatcher dispatcher) {
        post(event, dispatcher);
        return event;
    }

    void shutdown();

    void start();
}