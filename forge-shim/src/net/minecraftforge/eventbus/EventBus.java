/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.eventbus;

import net.jodah.typetools.TypeResolver;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.GenericEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.IEventBusInvokeDispatcher;
import net.minecraftforge.eventbus.api.IEventListener;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Minimal synchronous event bus with the MinecraftForge 6.x API shape.
 *
 * <p>The consumer-only {@code addListener} overloads recover the event type from the lambda with
 * {@code TypeResolver}, the same way the NeoForge shim bus does, so method references such as
 * {@code bus.addListener(this::onCommonSetup)} reach the right event.</p>
 */
public final class EventBus implements IEventBus {

    private final Map<Class<?>, List<Consumer<?>>> listeners = new ConcurrentHashMap<>();

    @Override
    public void register(Object target) {
        scan(target.getClass(), target);
    }

    /** Registers the static {@code @SubscribeEvent} methods of a subscriber class. */
    public void registerStatic(Class<?> subscriber) {
        scan(subscriber, null);
    }

    private void scan(Class<?> type, Object target) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (!method.isAnnotationPresent(SubscribeEvent.class) || method.getParameterCount() != 1) {
                    continue;
                }
                if (target == null && !java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                    continue;
                }
                Class<?> eventType = method.getParameterTypes()[0];
                if (!Event.class.isAssignableFrom(eventType)) {
                    continue;
                }
                method.setAccessible(true);
                Object receiver = target;
                add(eventType, event -> {
                    try {
                        method.invoke(receiver, event);
                    } catch (Throwable t) {
                        reportListenerFailure(t);
                    }
                });
            }
        }
    }

    private void add(Class<?> type, Consumer<?> listener) {
        listeners.computeIfAbsent(type, k -> new ArrayList<>()).add(listener);
    }

    private static void reportListenerFailure(Throwable t) {
        Throwable cause = t.getCause() != null ? t.getCause() : t;
        Throwable root = cause;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        System.out.println("[Puzzle] Forge event listener failed: " + cause
                + (root != cause ? " | root: " + root : ""));
        if (System.getProperty("puzzle.debug.events") != null
                || System.getProperty("puzzle.debug.registry") != null
                || root != cause) {
            root.printStackTrace(System.out);
        }
    }

    @Override
    public <T extends Event> void addListener(Consumer<T> consumer) {
        addResolved(consumer);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Consumer<T> consumer) {
        addResolved(consumer);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled,
                                              Consumer<T> consumer) {
        addResolved(consumer);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled,
                                              Class<T> eventType, Consumer<T> consumer) {
        add(eventType, consumer);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             Consumer<T> consumer) {
        addResolved(consumer);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             Consumer<T> consumer) {
        addResolved(consumer);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             boolean receiveCancelled,
                                                                             Consumer<T> consumer) {
        addResolved(consumer);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             boolean receiveCancelled,
                                                                             Class<T> eventType,
                                                                             Consumer<T> consumer) {
        add(eventType, consumer);
    }

    private void addResolved(Consumer<?> consumer) {
        Class<?> type = TypeResolver.resolveRawArgument(Consumer.class, consumer.getClass());
        if (type == null || type == Object.class || type == TypeResolver.Unknown.class) {
            System.out.println("[Puzzle] could not resolve the event type of Forge listener " + consumer
                    + "; it will never be called");
            return;
        }
        add(type, consumer);
    }

    @Override
    public void unregister(Object target) {
        // Listeners are held as lambdas; there is no reverse mapping to the owning instance.
    }

    @Override
    @SuppressWarnings("unchecked")
    public boolean post(Event event) {
        for (Class<?> type = event.getClass(); type != null && type != Object.class;
             type = type.getSuperclass()) {
            for (Consumer<?> listener : listeners.getOrDefault(type, List.of())) {
                try {
                    ((Consumer<Event>) listener).accept(event);
                } catch (Throwable t) {
                    reportListenerFailure(t);
                }
            }
        }
        return event.isCancelable() && event.isCanceled();
    }

    @Override
    public boolean post(Event event, IEventBusInvokeDispatcher dispatcher) {
        return post(event);
    }

    @Override
    public void shutdown() {
    }

    @Override
    public void start() {
    }

    /** Debug helper: how many listeners are registered for a concrete event type. */
    public int listenerCount(Class<?> eventType) {
        List<Consumer<?>> found = listeners.get(eventType);
        return found == null ? 0 : found.size();
    }
}