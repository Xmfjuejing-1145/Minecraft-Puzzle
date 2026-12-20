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

import net.minecraftforge.eventbus.api.IEventListener;

import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;

/**
 * Listener factory SPI mirrored after {@code net.minecraftforge.eventbus.IEventListenerFactory} in
 * {@code eventbus-6.2.33.jar} (signature verified with {@code javap}).
 *
 * <p>The reference factory is invoked per {@code @SubscribeEvent} method; the shim's default
 * implementation builds a reflective listener that invokes the method on the bound target object.
 * The factory is the real assembly path used by {@link EventBus#register(Object)} to turn a
 * subscriber method into an {@link IEventListener}, rather than an inline anonymous consumer.</p>
 */
public interface IEventListenerFactory {

    /**
     * Creates the listener that dispatches {@code event}s to the given subscriber method.
     *
     * @param method the {@code @SubscribeEvent} method (single event parameter)
     * @param target the subscriber instance, or {@code null} for a static method
     */
    IEventListener create(Method method, Object target) throws InstantiationException,
            IllegalAccessException, IllegalArgumentException, InvocationTargetException,
            NoSuchMethodException, SecurityException, ClassNotFoundException;

    /** Unique listener name derived from the method, matching the reference default format. */
    default String getUniqueName(Method method) {
        return String.format("%s.__%s_%s_%s",
                method.getDeclaringClass().getPackageName(),
                method.getDeclaringClass().getSimpleName(),
                method.getName(),
                method.getParameterTypes()[0].getSimpleName());
    }
}
