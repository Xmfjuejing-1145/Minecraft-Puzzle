/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
package dev.architectury.event;

import com.google.common.reflect.AbstractInvocationHandler;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Architectury event factory: builds {@link Event} instances over a shared listener list.
 *
 * <p>Shape and invocation semantics follow Architectury 13.x {@code dev.architectury.event.EventFactory}
 * (verified against {@code architectury-13.0.8-neoforge.jar} bytecode):</p>
 *
 * <ul>
 *   <li>{@link #createLoop(Class)} — a dynamic proxy fans out every call to all listeners in
 *       registration order; the proxy returns {@code null} (void listener methods) or, for
 *       value-returning methods, the last listener's result.</li>
 *   <li>{@link #createEventResult(Class)} — fans out until a listener returns an interrupting
 *       {@link EventResult}; otherwise {@link EventResult#pass()}.</li>
 *   <li>{@link #createCompoundEventResult(Class)} — same, for
 *       {@link CompoundEventResult#pass()}.</li>
 *   <li>{@link #createEventActorLoop(Class)} — fans out to every {@link EventActor} until one
 *       interrupts; otherwise {@link EventResult#pass()}.</li>
 *   <li>{@link #createConsumerLoop(Class)} — forwards the accepted value to every consumer.</li>
 * </ul>
 *
 * <p>The varargs overloads mirror upstream: they require an <em>empty</em> array and derive the
 * listener interface from the array's component type (so a typed call site such as
 * {@code EventFactory.<PlayerJoin>createLoop()} still carries {@code PlayerJoin.class}).</p>
 *
 * <p>The Forge-bus → Architectury common/client event bridge lives in
 * {@link EventHandler#init()} and {@link ClientEventHandler}; the generic
 * {@code attachToForge*} helpers below remain shape stubs (residual, FORGE_COMPAT §7.8).</p>
 */
public final class EventFactory {

    private EventFactory() {
    }

    /** Internal list-backed event. */
    private static final class EventImpl<T> implements Event<T> {

        private final CopyOnWriteArrayList<T> listeners = new CopyOnWriteArrayList<>();
        private final Function<List<T>, T> aggregator;

        private EventImpl(Function<List<T>, T> aggregator) {
            this.aggregator = aggregator;
        }

        @Override
        public T invoker() {
            return aggregator.apply(List.copyOf(listeners));
        }

        @Override
        public void register(T listener) {
            if (listener != null && !listeners.contains(listener)) {
                listeners.add(listener);
            }
        }

        @Override
        public void unregister(T listener) {
            listeners.remove(listener);
        }

        @Override
        public boolean isRegistered(T listener) {
            return listeners.contains(listener);
        }

        @Override
        public void clearListeners() {
            listeners.clear();
        }
    }

    /** Build an event whose invoker applies the supplied aggregator over the listener list. */
    public static <T> Event<T> of(Function<List<T>, T> invoker) {
        return new EventImpl<>(invoker);
    }

    private static <T, R> R invokeMethod(T listener, Method method, Object[] args) throws Throwable {
        @SuppressWarnings("unchecked")
        R result = (R) MethodHandles.lookup().unreflect(method).bindTo(listener).invokeWithArguments(args);
        return result;
    }

    /**
     * Loop event (varargs parity overload). The array must be empty; its component type is the
     * listener interface.
     */
    @SafeVarargs
    public static <T> Event<T> createLoop(T... examples) {
        if (examples.length != 0) {
            throw new IllegalStateException("array must be empty!");
        }
        @SuppressWarnings("unchecked")
        Class<T> componentType = (Class<T>) examples.getClass().getComponentType();
        return createLoop(componentType);
    }

    /**
     * Loop event: the invoker proxy fans out to every listener in registration order; the proxy
     * returns the last listener's result (or {@code null} for void listener methods).
     */
    @SuppressWarnings("unchecked")
    public static <T> Event<T> createLoop(Class<T> type) {
        Objects.requireNonNull(type, "type");
        return of(listeners -> (T) Proxy.newProxyInstance(EventFactory.class.getClassLoader(),
                new Class<?>[]{type}, new AbstractInvocationHandler() {
                    @Override
                    protected Object handleInvocation(Object proxy, Method method, Object[] args)
                            throws Throwable {
                        for (T listener : listeners) {
                            invokeMethod(listener, method, args);
                        }
                        return null;
                    }
                }));
    }

    /** Result event (varargs parity overload); the array must be empty. */
    @SafeVarargs
    public static <T> Event<T> createEventResult(T... examples) {
        if (examples.length != 0) {
            throw new IllegalStateException("array must be empty!");
        }
        @SuppressWarnings("unchecked")
        Class<T> componentType = (Class<T>) examples.getClass().getComponentType();
        return createEventResult(componentType);
    }

    /** Result event: the first interrupting result wins; otherwise {@link EventResult#pass()}. */
    @SuppressWarnings("unchecked")
    public static <T> Event<T> createEventResult(Class<T> type) {
        Objects.requireNonNull(type, "type");
        return of(listeners -> (T) Proxy.newProxyInstance(EventFactory.class.getClassLoader(),
                new Class<?>[]{type}, new AbstractInvocationHandler() {
                    @Override
                    protected Object handleInvocation(Object proxy, Method method, Object[] args)
                            throws Throwable {
                        for (T listener : listeners) {
                            EventResult result = Objects.requireNonNull(invokeMethod(listener, method, args));
                            if (result.interruptsFurtherEvaluation()) {
                                return result;
                            }
                        }
                        return EventResult.pass();
                    }
                }));
    }

    /** Compound result event (varargs parity overload); the array must be empty. */
    @SafeVarargs
    public static <T> Event<T> createCompoundEventResult(T... examples) {
        if (examples.length != 0) {
            throw new IllegalStateException("array must be empty!");
        }
        @SuppressWarnings("unchecked")
        Class<T> componentType = (Class<T>) examples.getClass().getComponentType();
        return createCompoundEventResult(componentType);
    }

    /** Compound result event: the first interrupting compound result wins; otherwise a pass. */
    @SuppressWarnings("unchecked")
    public static <T> Event<T> createCompoundEventResult(Class<T> type) {
        Objects.requireNonNull(type, "type");
        return of(listeners -> (T) Proxy.newProxyInstance(EventFactory.class.getClassLoader(),
                new Class<?>[]{type}, new AbstractInvocationHandler() {
                    @Override
                    protected Object handleInvocation(Object proxy, Method method, Object[] args)
                            throws Throwable {
                        for (T listener : listeners) {
                            CompoundEventResult<?> result =
                                    Objects.requireNonNull(invokeMethod(listener, method, args));
                            if (result.interruptsFurtherEvaluation()) {
                                return result;
                            }
                        }
                        return CompoundEventResult.pass();
                    }
                }));
    }

    /** Consumer loop event: the invoker forwards each accepted value to every registered consumer. */
    @SafeVarargs
    public static <T> Event<Consumer<T>> createConsumerLoop(T... examples) {
        if (examples.length != 0) {
            throw new IllegalStateException("array must be empty!");
        }
        @SuppressWarnings("unchecked")
        Class<T> componentType = (Class<T>) examples.getClass().getComponentType();
        return createConsumerLoop(componentType);
    }

    /** Class-typed overload of {@link #createConsumerLoop(Object...)}. */
    public static <T> Event<Consumer<T>> createConsumerLoop(Class<T> type) {
        return of(listeners -> value -> {
            for (Consumer<T> consumer : listeners) {
                consumer.accept(value);
            }
        });
    }

    /** Actor loop event (varargs parity overload); the array must be empty. */
    @SafeVarargs
    public static <T> Event<EventActor<T>> createEventActorLoop(T... examples) {
        if (examples.length != 0) {
            throw new IllegalStateException("array must be empty!");
        }
        @SuppressWarnings("unchecked")
        Class<T> componentType = (Class<T>) examples.getClass().getComponentType();
        return createEventActorLoop(componentType);
    }

    /** Actor loop event: the invoker acts on the target through every actor, first interrupt wins. */
    public static <T> Event<EventActor<T>> createEventActorLoop(Class<T> type) {
        return of(listeners -> target -> {
            for (EventActor<T> actor : listeners) {
                EventResult result = actor.act(target);
                if (result != null && result.interruptsFurtherEvaluation()) {
                    return result;
                }
            }
            return EventResult.pass();
        });
    }

    // ------------------------------------------------------------------ Forge bridge

    /**
     * Attaches the consumer event to the Forge {@code EVENT_BUS}: every received Forge event is
     * posted to the bus; the event is returned unchanged. Delegates to
     * {@link dev.architectury.event.forge.EventFactoryImpl}.
     */
    public static <T> Event<Consumer<T>> attachToForge(Event<Consumer<T>> event) {
        return dev.architectury.event.forge.EventFactoryImpl.attachToForge(event);
    }

    /**
     * Attaches the actor event to the Forge {@code EVENT_BUS}: the actor posts the target Forge
     * event to the bus and returns a pass result. Delegates to
     * {@link dev.architectury.event.forge.EventFactoryImpl}.
     */
    public static <T> Event<EventActor<T>> attachToForgeEventActor(Event<EventActor<T>> event) {
        return dev.architectury.event.forge.EventFactoryImpl.attachToForgeEventActor(event);
    }

    /**
     * Attaches the cancellable actor event to the Forge {@code EVENT_BUS}: the actor posts the
     * target Forge event; a cancelled cancellable bus event reports an interrupt-false result.
     * Delegates to {@link dev.architectury.event.forge.EventFactoryImpl}.
     */
    public static <T> Event<EventActor<T>> attachToForgeEventActorCancellable(Event<EventActor<T>> event) {
        return dev.architectury.event.forge.EventFactoryImpl.attachToForgeEventActorCancellable(event);
    }

    /** Convenience list copy for aggregators that snapshot listeners. */
    static <T> List<T> snapshot(List<T> listeners) {
        return new ArrayList<>(listeners);
    }
}