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
package net.minecraftforge.eventbus.api;

import net.minecraftforge.eventbus.ListenerList;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Base class of every Forge event (API-compatible subset of Forge 1.21.1).
 *
 * <p>Verified against {@code eventbus-6.2.31.jar} with {@code javap}: {@link #isCancelable()} and
 * {@link #hasResult()} are both resolved from annotations on the event class (walking the superclass
 * chain), cached through a {@link ClassValue}; the {@link Result} field starts at {@link Result#DEFAULT}.
 * The bus itself never merges DENY/ALLOW across listeners: each listener reads and writes the mutable
 * field, and precedence between results is enforced by the consumer code that calls {@link #getResult()}.
 *
 * <p>Cancellation semantics mirror the real {@code Event#setCanceled(boolean)} bytecode:
 * <ol>
 *   <li>a non-cancelable event throws {@link UnsupportedOperationException} (message carries the event
 *       class canonical name);</li>
 *   <li>cancelling after the MONITOR phase throws {@link IllegalStateException};</li>
 *   <li>otherwise the canceled flag is written.</li>
 * </ol>
 * The real bus tracks the phase internally through {@code seenPhase} and stamps the phase before each
 * listener group; this shim approximates that with the {@code phase} field marked by the bus on
 * dispatch. {@code seenPhase} reports {@code phase != null && phase.ordinal() >= phase.ordinal()},
 * matching the real eventbus bytecode.
 */
public class Event {

    private boolean isCanceled;
    private Result result = Result.DEFAULT;
    private EventPriority phase;

    private static final ClassValue<Boolean> CANCELABLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return hasAnnotation(type, Cancelable.class);
        }
    };

    private static final ClassValue<Boolean> HAS_RESULT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return hasAnnotation(type, HasResult.class);
        }
    };

    private static boolean hasAnnotation(Class<?> type, Class<? extends java.lang.annotation.Annotation> annotation) {
        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            if (current.isAnnotationPresent(annotation)) {
                return true;
            }
        }
        return false;
    }

    public boolean isCancelable() {
        return CANCELABLE.get(getClass());
    }

    public boolean isCanceled() {
        return isCanceled;
    }

    public void setCanceled(boolean canceled) {
        if (!isCancelable()) {
            throw new UnsupportedOperationException(
                    "Attempted to call Event#setCanceled() on a non-cancelable event of type: "
                            + getClass().getCanonicalName());
        }
        if (seenPhase(EventPriority.MONITOR)) {
            throw new IllegalStateException(
                    "Attempted to call Event#setCanceled() after the MONITOR phase");
        }
        isCanceled = canceled;
    }

    public void cancel() {
        setCanceled(true);
    }

    /**
     * Real eventbus internal check: the event has already been (or is being) dispatched in a phase
     * whose ordinal is {@code >= phase.ordinal()}. {@code null} (not yet dispatched) counts as unseen.
     */
    private boolean seenPhase(EventPriority phase) {
        return this.phase != null && this.phase.ordinal() >= phase.ordinal();
    }

    /**
     * {@code true} only for events annotated with {@link HasResult} (Forge 6.x semantics: the
     * annotation, not an implemented interface, decides whether an event carries a {@link Result}).
     */
    public boolean hasResult() {
        return HAS_RESULT.get(getClass());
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

    /**
     * Marks the phase the bus is dispatching in. Mirrors the real eventbus guards: a null argument is
     * rejected, and moving to an earlier/equal phase after the event was already dispatched throws
     * {@link IllegalArgumentException}. The bus stamps the phase per listener group in monotonic
     * {@code HIGHEST → MONITOR} order, so this never fires during normal dispatch.
     */
    public void setPhase(EventPriority phase) {
        java.util.Objects.requireNonNull(phase, "setPhase argument must not be null");
        if (seenPhase(phase)) {
            throw new IllegalArgumentException(
                    "Attempted to set event phase to " + phase + " when already " + this.phase);
        }
        this.phase = phase;
    }

    /**
     * Internal listener registry for the runtime event class, mirroring the reference
     * {@code Event#getListenerList()} bytecode: the list is fetched through
     * {@link EventListenerHelper#getListenerListInternal(Class, boolean)} with the child flag set.
     */
    public ListenerList getListenerList() {
        return EventListenerHelper.getListenerListInternal(getClass(), true);
    }

    /**
     * Marks an event class as carrying a tri-state {@link Result}. This mirrors the real
     * {@code net.minecraftforge.eventbus.api.Event.HasResult} nested annotation (RUNTIME retention,
     * TYPE target); the bus resolves {@link #hasResult()} through a {@link ClassValue} over the
     * class and its superclasses.
     */
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE)
    public @interface HasResult {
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
