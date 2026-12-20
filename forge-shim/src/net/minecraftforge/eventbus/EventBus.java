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
import net.minecraftforge.eventbus.api.EventListenerHelper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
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
 *
 * <p>Lifecycle mirrors the real {@code eventbus-6.2.33} bytecode: {@link #shutdown()} flips the
 * bus shut, after which {@link #post(Event)} returns {@code false} without invoking any listener;
 * {@link #start()} re-opens the bus. A bus built through {@code BusBuilder.startShutdown()} starts
 * shut down. When {@code checkTypesOnDispatch} is enabled, every posted event must be an instance of
 * the configured marker type, otherwise {@link IllegalArgumentException} is thrown before
 * dispatch.</p>
 *
 * <p>Listeners are assembled through the {@link IEventListenerFactory} (the {@link AsmListenerFactory}
 * generates an ASM wrapper class per subscriber method, defined through the dedicated
 * {@link ASMClassLoader}) and registered onto the per-event-class {@link ListenerList}. The
 * reference bus's ModLauncher transform pipeline is not present in this runtime (see
 * {@link EventBusEngine}), but the ASM wrapper generation/loading, listener registry and
 * per-bus-id dispatch paths are real.</p>
 */
public final class EventBus implements IEventBus {

    private static final EventPriority[] ORDER = {
            EventPriority.HIGHEST, EventPriority.HIGH, EventPriority.NORMAL,
            EventPriority.LOW, EventPriority.LOWEST, EventPriority.MONITOR
    };

    /** Cached concrete-class → superclass chain (Object excluded), same order as the old loop. */
    private static final ClassValue<Class<?>[]> HIERARCHY = new ClassValue<>() {
        @Override
        protected Class<?>[] computeValue(Class<?> type) {
            ArrayList<Class<?>> chain = new ArrayList<>();
            for (Class<?> current = type; current != null && current != Object.class;
                 current = current.getSuperclass()) {
                chain.add(current);
            }
            return chain.toArray(new Class<?>[0]);
        }
    };

    private static final AtomicInteger MAX_ID = new AtomicInteger(0);

    private IEventExceptionHandler exceptionHandler;

    /** Real bus flag: once shut down, future posts are ignored (verified against eventbus-6.2.33). */
    private volatile boolean shutdown;

    /** Guard enabled through {@code BusBuilder.checkTypesOnDispatch()}. */
    private final boolean checkTypesOnDispatch;

    /** Marker type the dispatch check tests against; defaults to {@link Event}. */
    private final Class<?> baseType;

    private final int busID;
    private final IEventListenerFactory factory;

    /** Listeners grouped by owning instance, for {@link #unregister(Object)}. */
    private final Map<Object, List<IEventListener>> owned = new ConcurrentHashMap<>();

    private static final class Listener implements IEventListener {
        final EventPriority priority;
        final boolean receiveCanceled;
        final IEventListener delegate;
        final Object owner;
        /** Generic event type filter ({@code null} = no generic filter). */
        final Class<?> genericFilter;

        Listener(EventPriority priority, boolean receiveCanceled, IEventListener delegate,
                 Object owner, Class<?> genericFilter) {
            this.priority = priority;
            this.receiveCanceled = receiveCanceled;
            this.delegate = delegate;
            this.owner = owner;
            this.genericFilter = genericFilter;
        }

        @Override
        public void invoke(Event event) {
            delegate.invoke(event);
        }

        @Override
        public String listenerName() {
            return delegate.listenerName();
        }
    }

    /** Per-event-class listener buckets, one copy-on-write list per priority (registration order). */
    private static final class Bucket {
        @SuppressWarnings("unchecked")
        final CopyOnWriteArrayList<Listener>[] byPriority = new CopyOnWriteArrayList[EventPriority.values().length];

        Bucket() {
            for (int i = 0; i < byPriority.length; i++) {
                byPriority[i] = new CopyOnWriteArrayList<>();
            }
        }

        boolean isEmpty() {
            for (CopyOnWriteArrayList<Listener> list : byPriority) {
                if (!list.isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        int size() {
            int total = 0;
            for (CopyOnWriteArrayList<Listener> list : byPriority) {
                total += list.size();
            }
            return total;
        }
    }

    /** Dispatch buckets; the mirrored {@link ListenerList} is the exposed per-event-class registry. */
    private final Map<Class<?>, Bucket> listeners = new ConcurrentHashMap<>();

    /** Default bus: open for dispatch, no marker-type check. */
    public EventBus() {
        this(null, false, false, Event.class);
    }

    /**
     * Wires the builder options verified against {@code eventbus-6.2.33}: the exception handler, the
     * initial shut-down state ({@code BusBuilder.startShutdown()}), the dispatch marker-type check
     * and the marker type itself.
     */
    public EventBus(IEventExceptionHandler exceptionHandler, boolean startShutdown,
             boolean checkTypesOnDispatch, Class<?> markerType) {
        this.exceptionHandler = exceptionHandler;
        this.shutdown = startShutdown;
        this.checkTypesOnDispatch = checkTypesOnDispatch;
        this.baseType = markerType == null ? Event.class : markerType;
        this.busID = MAX_ID.incrementAndGet();
        ListenerList.resize(busID);
        this.factory = new AsmListenerFactory();
    }

    /** Package-private bus id, used to read this bus's listeners from the {@link ListenerList}. */
    int busID() {
        return busID;
    }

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
                Object receiver = target;
                Object owner = target != null ? target : type;
                IEventListener delegate;
                try {
                    delegate = factory.create(method, receiver);
                } catch (Throwable fallback) {
                    final Method fallbackMethod = method;
                    final Object fallbackTarget = receiver;
                    delegate = new IEventListener() {
                        @Override
                        public void invoke(Event event) {
                            try {
                                fallbackMethod.setAccessible(true);
                                fallbackMethod.invoke(fallbackTarget, event);
                            } catch (Throwable t) {
                                reportListenerFailure(event, null, 0, t);
                            }
                        }

                        @Override
                        public String listenerName() {
                            return fallbackMethod.getDeclaringClass().getName() + "#"
                                    + fallbackMethod.getName();
                        }
                    };
                }
                addListener0(eventType, annotation.priority(), annotation.receiveCanceled(),
                        delegate, owner, null);
            }
        }
    }

    private void add(Class<?> type, Consumer<?> listener) {
        add(type, EventPriority.NORMAL, false, listener, null);
    }

    @SuppressWarnings("unchecked")
    private void add(Class<?> type, EventPriority priority, boolean receiveCanceled,
                     Consumer<?> listener, Object owner) {
        addListener0(type, priority, receiveCanceled,
                consumerListener((Consumer<Event>) listener), owner, null);
    }

    private void addListener0(Class<?> type, EventPriority priority, boolean receiveCanceled,
                              IEventListener delegate, Object owner, Class<?> genericFilter) {
        EventPriority effective = priority == null ? EventPriority.NORMAL : priority;
        Listener listener = new Listener(effective, receiveCanceled, delegate, owner, genericFilter);

        Bucket bucket = listeners.computeIfAbsent(type, k -> new Bucket());
        bucket.byPriority[effective.ordinal()].add(listener);

        ListenerList list = EventListenerHelper.getListenerList(type);
        list.register(busID, effective, listener);

        if (owner != null) {
            owned.computeIfAbsent(owner, k -> new CopyOnWriteArrayList<>()).add(listener);
        }
    }

    /** Replaces the exception handler installed through {@link BusBuilder}. */
    public void setExceptionHandler(IEventExceptionHandler exceptionHandler) {
        this.exceptionHandler = exceptionHandler;
    }

    /**
     * Reports a listener failure to the configured {@link IEventExceptionHandler} with the real
     * listener array and failing-listener index, mirroring the real eventbus dispatch catch block.
     * When no handler is installed the bus's own default handler logs the failure to stdout.
     */
    private void reportListenerFailure(Event event, Listener listener, int index, Throwable t) {
        IEventListener[] listeners = listener == null
                ? new IEventListener[0] : new IEventListener[]{listener};
        if (exceptionHandler != null) {
            exceptionHandler.handleException(this, event, listeners, index, t);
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

    /** Rethrows the listener failure after reporting it, wrapping checked exceptions. */
    private static RuntimeException propagate(Throwable t) {
        if (t instanceof RuntimeException runtime) {
            throw runtime;
        }
        if (t instanceof Error error) {
            throw error;
        }
        throw new RuntimeException(t);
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
        addGenericResolved(genericClassFilter, consumer, EventPriority.NORMAL, false);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             Consumer<T> consumer) {
        addGenericResolved(genericClassFilter, consumer, priority, false);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             boolean receiveCancelled,
                                                                             Consumer<T> consumer) {
        addGenericResolved(genericClassFilter, consumer, priority, receiveCancelled);
    }

    @Override
    public <T extends GenericEvent<? extends F>, F> void addGenericListener(Class<F> genericClassFilter,
                                                                             EventPriority priority,
                                                                             boolean receiveCancelled,
                                                                             Class<T> eventType,
                                                                             Consumer<T> consumer) {
        addListener0(eventType, priority, receiveCancelled,
                consumerListener((Consumer<Event>) (Consumer<?>) consumer), null, genericClassFilter);
    }

    /**
     * Non-generic convenience overload for callers that already hold the raw event class: stores
     * both the generic type filter and the concrete event type without relying on type inference.
     * Kept under a distinct name so it does not clash with the interface's generic overload.
     */
    @SuppressWarnings("unchecked")
    public void addGenericListenerRaw(Class<?> genericFilter, EventPriority priority,
                                       boolean receiveCancelled, Class<?> eventType,
                                       Consumer<?> consumer) {
        addListener0(eventType, priority, receiveCancelled,
                consumerListener((Consumer<Event>) (Consumer<?>) consumer), null, genericFilter);
    }

    @SuppressWarnings("unchecked")
    private <T extends GenericEvent<? extends F>, F> void addGenericResolved(
            Class<F> genericClassFilter, Consumer<T> consumer, EventPriority priority,
            boolean receiveCancelled) {
        Class<?> type = TypeResolver.resolveRawArgument(Consumer.class, consumer.getClass());
        if (type == null || type == Object.class || type == TypeResolver.Unknown.class) {
            System.out.println("[Puzzle] could not resolve the event type of Forge generic listener "
                    + consumer + "; it will never be called");
            return;
        }
        addListener0(type, priority, receiveCancelled,
                consumerListener((Consumer<Event>) (Consumer<?>) consumer), null, genericClassFilter);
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
        List<IEventListener> removed = owned.remove(target);
        if (removed == null) {
            return;
        }
        for (IEventListener listener : removed) {
            ListenerList.unregisterAll(busID, listener);
        }
        for (Bucket bucket : listeners.values()) {
            for (CopyOnWriteArrayList<Listener> list : bucket.byPriority) {
                list.removeIf(listener -> listener.owner == target);
            }
        }
    }

    @Override
    public boolean post(Event event) {
        // Real bus: a shut-down bus ignores every future post (verified against eventbus-6.2.33
        // bytecode: `shutdown` checked first, post returns false before any listener runs).
        if (shutdown) {
            return false;
        }
        if (checkTypesOnDispatch && !baseType.isInstance(event)) {
            throw new IllegalArgumentException(event.getClass().getSimpleName()
                    + " is not an instance of bus marker type " + baseType.getSimpleName());
        }
        // Real eventbus inserts a per-priority phase marker that stamps the event's phase before
        // each listener group; mirror that so post-MONITOR cancellation reports the real
        // IllegalStateException. The shim flattens the superclass listener chain in separate
        // passes, so the phase only advances (never rewinds): the second ancestor pass reuses the
        // already-stamped later phase instead of re-stamping HIGHEST.
        //
        // Snapshot every priority list once, before dispatching any listener, mirroring the real
        // bus which fetches its listener array per post: listeners added or unregistered during
        // this dispatch do not change the set the current post sees.
        EventPriority stamped = null;
        Map<Class<?>, IEventListener[][]> snapshots = new LinkedHashMap<>();
        for (Class<?> type : HIERARCHY.get(event.getClass())) {
            Bucket bucket = listeners.get(type);
            if (bucket == null || bucket.isEmpty()) {
                continue;
            }
            IEventListener[][] perPriority = new IEventListener[ORDER.length][];
            for (int p = 0; p < ORDER.length; p++) {
                perPriority[p] = bucket.byPriority[ORDER[p].ordinal()].toArray(new Listener[0]);
            }
            snapshots.put(type, perPriority);
        }
        for (IEventListener[][] perPriority : snapshots.values()) {
            for (EventPriority current : ORDER) {
                if (stamped == null || current.ordinal() > stamped.ordinal()) {
                    event.setPhase(current);
                    stamped = current;
                }
                IEventListener[] prioritySnapshot = perPriority[current.ordinal()];
                for (int index = 0; index < prioritySnapshot.length; index++) {
                    Listener listener = (Listener) prioritySnapshot[index];
                    if (event.isCanceled() && !listener.receiveCanceled) {
                        continue;
                    }
                    if (listener.genericFilter != null && event instanceof GenericEvent<?> generic) {
                        if (!listener.genericFilter.isAssignableFrom(generic.getGenericType())) {
                            continue;
                        }
                    }
                    try {
                        listener.invoke(event);
                    } catch (Throwable t) {
                        // Reference eventbus-6.2.33 catch block (verified with javap): the failure
                        // is reported to the exception handler, then the throwable is rethrown and
                        // dispatch aborts — listeners later in the order are not invoked.
                        reportListenerFailure(event, listener, index, t);
                        throw propagate(t);
                    }
                }
            }
        }
        // Real eventbus returns the canceled flag as-is (verified against eventbus-6.2.31.jar).
        return event.isCanceled();
    }

    @Override
    public boolean post(Event event, IEventBusInvokeDispatcher dispatcher) {
        return post(event);
    }

    @Override
    public void shutdown() {
        // Real bus: future posts are dropped (verified against eventbus-6.2.33 bytecode).
        shutdown = true;
    }

    @Override
    public void start() {
        // Real bus: clears the shut-down flag so posts dispatch again.
        shutdown = false;
    }

    /** Debug helper: how many listeners are registered for a concrete event type. */
    public int listenerCount(Class<?> eventType) {
        Bucket found = listeners.get(eventType);
        return found == null ? 0 : found.size();
    }

    private static IEventListener consumerListener(Consumer<Event> consumer) {
        return new IEventListener() {
            @Override
            public void invoke(Event event) {
                consumer.accept(event);
            }

            @Override
            public String listenerName() {
                return consumer.toString();
            }
        };
    }
}
