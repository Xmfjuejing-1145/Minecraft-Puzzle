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
package dev.architectury.event.forge;

import dev.architectury.event.Event;
import dev.architectury.event.EventActor;
import dev.architectury.event.EventResult;
import net.minecraftforge.common.MinecraftForge;

import java.util.function.Consumer;

/**
 * Forge-side implementation backing {@link dev.architectury.event.EventFactory}'s
 * {@code attachToForge*} helpers.
 *
 * <p>Mirrors the upstream {@code dev.architectury.event.forge.EventFactoryImpl} in
 * {@code architectury-13.0.8-neoforge.jar}: the registered listener forwards the attached object to
 * the Forge {@link MinecraftForge#EVENT_BUS} whenever it is a Forge {@link net.minecraftforge.eventbus.api.Event};
 * the cancellable actor reports a cancelled bus event back as an {@link EventResult#interrupt(Boolean) interrupt
 * false} result.</p>
 */
public final class EventFactoryImpl {

    private EventFactoryImpl() {
    }

    /**
     * Registers a {@link Consumer} listener that forwards every received Forge event to the
     * {@code EVENT_BUS}; the Architectury event is returned unchanged.
     */
    public static <T> Event<Consumer<T>> attachToForge(Event<Consumer<T>> event) {
        event.register((Consumer<T>) target -> {
            if (target instanceof net.minecraftforge.eventbus.api.Event forgeEvent) {
                MinecraftForge.EVENT_BUS.post(forgeEvent);
            }
        });
        return event;
    }

    /**
     * Registers an {@link EventActor} listener that posts the target Forge event to the
     * {@code EVENT_BUS} and always returns {@link EventResult#pass()}.
     */
    public static <T> Event<EventActor<T>> attachToForgeEventActor(Event<EventActor<T>> event) {
        event.register((EventActor<T>) target -> {
            if (target instanceof net.minecraftforge.eventbus.api.Event forgeEvent) {
                MinecraftForge.EVENT_BUS.post(forgeEvent);
            }
            return EventResult.pass();
        });
        return event;
    }

    /**
     * Registers an {@link EventActor} listener that posts the target Forge event to the
     * {@code EVENT_BUS}; when the bus event is cancellable and cancelled, the actor returns an
     * {@link EventResult#interrupt(Boolean) interrupt false} result, otherwise {@link EventResult#pass()}.
     */
    public static <T> Event<EventActor<T>> attachToForgeEventActorCancellable(
            Event<EventActor<T>> event) {
        event.register((EventActor<T>) target -> {
            if (target instanceof net.minecraftforge.eventbus.api.Event forgeEvent) {
                MinecraftForge.EVENT_BUS.post(forgeEvent);
                if (forgeEvent.isCancelable() && forgeEvent.isCanceled()) {
                    return EventResult.interrupt(Boolean.FALSE);
                }
            }
            return EventResult.pass();
        });
        return event;
    }
}
