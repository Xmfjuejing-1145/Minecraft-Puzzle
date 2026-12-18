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
import net.minecraftforge.eventbus.api.IEventExceptionHandler;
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
 *
 * <p>Dispatch semantics mirror Forge 6.x: listeners run {@code HIGHEST} → {@code LOWEST} in
 * registration order within a priority; once an event is canceled only listeners registered with
 * {@code receiveCanceled = true} are called; {@code @SubscribeEvent(priority / receiveCanceled)}
 * controls the same fields for annotated methods; {@link #unregister(Object)} removes every
 * listener owned by the given instance (or static subscriber class).</p>
 */
public final class EventBus implements IEventBus {

    private static final EventPriority[] ORDER = {
            EventPriority.HIGHEST, EventPriority.HIGH, EventPriority.NORMAL,
            EventPriority.LOW, EventPriority.LOWEST, EventPriority.MONITOR
    };

    private IEventExceptionHandler exceptionHandler;

    private static final class Listener {
        final EventPriority priority;
        final boolean receiveCanceled;
        final Consumer<Event> consumer;
        final Object owner;

        Listener(EventPriority priority, boolean receiveCanceled, Consumer<Event> consumer, Object owner) {
            this.priority = priority;
            this.receiveCanceled = receiveCanceled;
            this.consumer = consumer;
            this.owner = owner;
        }
    }

    private final Map<Class<?>, List<Listener>> listeners = new ConcurrentHashMap<>();

    @Override
    public void register(Object target) {
        if (target != null) {
            scan(target.getClass(), target);
        }
    }

    /** Registers the static {@code @SubscribeEvent} methods of a subscriber class. */
    public void registerStatic(Class<?> subscriber) {
        if (subscriber != null) {
            scan(subscriber, null);
        }
    }

    private void scan(Class<?> type, Object target) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                SubscribeEvent annotation = method.getAnnotation(SubscribeEvent.class);
                if (annotation == null || method.getParameterCount() != 1) {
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
                Object owner = target != null ? target : type;
                add(eventType, annotation.priority(), annotation.receiveCanceled(), (Event event) -> {
                    try {
                        method.invoke(receiver, event);
                    } catch (Throwable t) {
                        reportListenerFailure(event, t);
                    }
                }, owner);
            }
        }
    }

    private void add(Class<?> type, Consumer<?> listener) {
        add(type, EventPriority.NORMAL, false, listener, null);
    }

    @SuppressWarnings("unchecked")
    private void add(Class<?> type, EventPriority priority, boolean receiveCanceled,
                     Consumer<?> listener, Object owner) {
        EventPriority effective = priority == null ? EventPriority.NORMAL : priority;
        listeners.computeIfAbsent(type, k -> new ArrayList<>())
                .add(new Listener(effective, receiveCanceled, (Consumer<Event>) listener, owner));
    }

    /** Replaces the exception handler installed through {@link BusBuilder}. */
    public void setExceptionHandler(IEventExceptionHandler exceptionHandler) {
        this.exceptionHandler = exceptionHandler;
    }

    private void reportListenerFailure(Event event, Throwable t) {
        if (exceptionHandler != null) {
            exceptionHandler.handleException(this, event, new IEventListener[0], 0, t);
            return;
        }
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
        addResolved(consumer, EventPriority.NORMAL, false);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Consumer<T> consumer) {
        addResolved(consumer, priority, false);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled,
                                              Consumer<T> consumer) {
        addResolved(consumer, priority, receiveCancelled);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCancelled,
                                              Class<T> eventType, Consumer<T> consumer) {
        add(eventType, priority, receiveCancelled, consumer, null);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             Consumer<T> consumer) {
        addResolved(consumer, EventPriority.NORMAL, false);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             Consumer<T> consumer) {
        addResolved(consumer, priority, false);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             boolean receiveCancelled,
                                                                             Consumer<T> consumer) {
        addResolved(consumer, priority, receiveCancelled);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             boolean receiveCancelled,
                                                                             Class<T> eventType,
                                                                             Consumer<T> consumer) {
        add(eventType, priority, receiveCancelled, consumer, null);
    }

    private void addResolved(Consumer<?> consumer, EventPriority priority, boolean receiveCancelled) {
        Class<?> type = TypeResolver.resolveRawArgument(Consumer.class, consumer.getClass());
        if (type == null || type == Object.class || type == TypeResolver.Unknown.class) {
            System.out.println("[Puzzle] could not resolve the event type of Forge listener " + consumer
                    + "; it will never be called");
            return;
        }
        add(type, priority, receiveCancelled, consumer, null);
    }

    @Override
    public void unregister(Object target) {
        if (target == null) {
            return;
        }
        for (List<Listener> list : listeners.values()) {
            list.removeIf(listener -> listener.owner == target);
        }
    }

    @Override
    public boolean post(Event event) {
        for (Class<?> type = event.getClass(); type != null && type != Object.class;
             type = type.getSuperclass()) {
            List<Listener> list = listeners.get(type);
            if (list == null || list.isEmpty()) {
                continue;
            }
            List<Listener> snapshot;
            synchronized (list) {
                snapshot = new ArrayList<>(list);
            }
            for (EventPriority current : ORDER) {
                for (Listener listener : snapshot) {
                    if (listener.priority != current) {
                        continue;
                    }
                    if (event.isCanceled() && !listener.receiveCanceled) {
                        continue;
                    }
                    try {
                        listener.consumer.accept(event);
                    } catch (Throwable t) {
                        reportListenerFailure(event, t);
                    }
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
        List<Listener> found = listeners.get(eventType);
        return found == null ? 0 : found.size();
    }
}