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

/**
 * Marker for a single event listener (Forge 6.x event bus).
 *
 * <p>Verified against {@code eventbus-6.2.33.jar} with {@code javap}: the listener receives the
 * event through {@link #invoke(Event)}; {@link #listenerName()} defaults to the implementation
 * class name, the same as the reference bytecode.</p>
 */
public interface IEventListener {

    /** Invokes this listener for the dispatched event. */
    void invoke(Event event);

    /** Human-readable listener name used by diagnostics and the exception handler. */
    default String listenerName() {
        return getClass().getName();
    }
}
