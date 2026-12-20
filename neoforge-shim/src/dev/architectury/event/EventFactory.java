/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 *
 * Commercial license: see COMMERCIAL.md.
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
package dev.architectury.event;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Architectury event factory: builds {@link Event} instances over a shared listener list.
 *
 * <p>Shape follows Architectury 13.x {@code dev.architectury.event.EventFactory}. The listener list
 * is a {@link CopyOnWriteArrayList}; each factory supplies the aggregator the invoker applies to
 * the current listeners. The Forge-bus → Architectury common-event bridge lives in
 * {@link EventHandler#init()} (round13: lifecycle / player join-quit / server, level and player
 * tick); the generic {@code attachToForge*} helpers below are still shape stubs and listed as a
 * residual in FORGE_COMPAT §7.8.</p>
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

    /**
     * Loop event: the invoker fans out to every listener in registration order; the returned value
     * is the last listener's result. {@code examples} / the class are accepted for API parity and
     * are not inspected.
     */
    @SafeVarargs
    public static <T> Event<T> createLoop(T... examples) {
        return new EventImpl<>(listeners -> {
            T last = null;
            for (T listener : listeners) {
                last = listener;
            }
            return last;
        });
    }

    /** Class-typed overload of {@link #createLoop(Object...)}. */
    public static <T> Event<T> createLoop(Class<T> type) {
        return createLoop((T[]) null);
    }

    /** Result event: the first interrupting result wins; otherwise {@link EventResult#pass()}. */
    @SafeVarargs
    public static <T extends EventResult> Event<T> createEventResult(T... examples) {
        return new EventImpl<>(listeners -> {
            for (T result : listeners) {
                if (result != null && result.interruptsFurtherEvaluation()) {
                    return result;
                }
            }
            @SuppressWarnings("unchecked")
            T pass = (T) EventResult.pass();
            return pass;
        });
    }

    /** Class-typed overload of {@link #createEventResult(Object...)}. */
    public static <T extends EventResult> Event<T> createEventResult(Class<T> type) {
        return createEventResult((T[]) null);
    }

    /** Compound result event: the first interrupting compound result wins; otherwise a pass. */
    @SafeVarargs
    public static <T extends CompoundEventResult<?>> Event<T> createCompoundEventResult(T... examples) {
        return new EventImpl<>(listeners -> {
            for (T result : listeners) {
                if (result != null && result.interruptsFurtherEvaluation()) {
                    return result;
                }
            }
            @SuppressWarnings("unchecked")
            T pass = (T) CompoundEventResult.pass();
            return pass;
        });
    }

    /** Class-typed overload of {@link #createCompoundEventResult(Object...)}. */
    public static <T extends CompoundEventResult<?>> Event<T> createCompoundEventResult(Class<T> type) {
        return createCompoundEventResult((T[]) null);
    }

    /** Consumer loop event: the invoker forwards each accepted value to every registered consumer. */
    @SafeVarargs
    public static <T> Event<Consumer<T>> createConsumerLoop(T... examples) {
        return new EventImpl<>(listeners -> value -> {
            for (Consumer<T> consumer : listeners) {
                consumer.accept(value);
            }
        });
    }

    /** Class-typed overload of {@link #createConsumerLoop(Object...)}. */
    public static <T> Event<Consumer<T>> createConsumerLoop(Class<T> type) {
        return createConsumerLoop((T[]) null);
    }

    /** Actor loop event: the invoker acts on the target through every actor, first interrupt wins. */
    @SafeVarargs
    public static <T> Event<EventActor<T>> createEventActorLoop(T... examples) {
        return new EventImpl<>(listeners -> target -> {
            for (EventActor<T> actor : listeners) {
                EventResult result = actor.act(target);
                if (result != null && result.interruptsFurtherEvaluation()) {
                    return result;
                }
            }
            return EventResult.pass();
        });
    }

    /** Class-typed overload of {@link #createEventActorLoop(Object...)}. */
    public static <T> Event<EventActor<T>> createEventActorLoop(Class<T> type) {
        return createEventActorLoop((T[]) null);
    }

    // ------------------------------------------------------------------ Forge bridge stubs

    /**
     * Shape stub: real Architectury attaches the consumer event to the Forge event bus. In this
     * slice the bus bridge is not wired; the event is returned unchanged.
     */
    public static <T> Event<Consumer<T>> attachToForge(Event<Consumer<T>> event) {
        return event;
    }

    /**
     * Shape stub: real Architectury attaches the actor event to the Forge event bus. Returned
     * unchanged here; bus bridge is a residual for a later slice.
     */
    public static <T> Event<EventActor<T>> attachToForgeEventActor(Event<EventActor<T>> event) {
        return event;
    }

    /**
     * Shape stub: real Architectury attaches the cancellable actor event to the Forge event bus.
     * Returned unchanged here; bus bridge is a residual for a later slice.
     */
    public static <T> Event<EventActor<T>> attachToForgeEventActorCancellable(Event<EventActor<T>> event) {
        return event;
    }

    /** Convenience list copy for aggregators that snapshot listeners. */
    static <T> List<T> snapshot(List<T> listeners) {
        return new ArrayList<>(listeners);
    }
}
