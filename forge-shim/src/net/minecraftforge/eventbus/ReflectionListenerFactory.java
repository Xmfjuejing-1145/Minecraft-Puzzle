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

import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventListener;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

/**
 * Default {@link IEventListenerFactory}: turns a {@code @SubscribeEvent} method into a reflective
 * {@link IEventListener}. The method handle is bound to the subscriber instance (or left static),
 * mirroring the reference factory's per-method listener assembly.
 */
public final class ReflectionListenerFactory implements IEventListenerFactory {

    @Override
    public IEventListener create(Method method, Object target) throws InstantiationException,
            IllegalAccessException, NoSuchMethodException, SecurityException {
        method.setAccessible(true);
        MethodHandle raw = MethodHandles.lookup().unreflect(method);
        if (target != null) {
            raw = raw.bindTo(target);
        }
        MethodHandle handle = raw.asType(MethodType.methodType(void.class, Event.class));
        return new ReflectiveMethodListener(method, handle, target);
    }

    /** Listener backed by the bound method handle; reflective invoke fallback for handle errors. */
    private static final class ReflectiveMethodListener implements IEventListener {
        private final Method method;
        private final MethodHandle handle;
        private final Object target;

        ReflectiveMethodListener(Method method, MethodHandle handle, Object target) {
            this.method = method;
            this.handle = handle;
            this.target = target;
        }

        @Override
        public void invoke(Event event) {
            try {
                handle.invokeExact(event);
            } catch (Throwable t) {
                // The handle rejected the call itself; fall back to reflection, unwrapping any
                // InvocationTargetException so the listener's original exception reaches the bus
                // exception handler unchanged.
                try {
                    method.invoke(target, event);
                } catch (java.lang.reflect.InvocationTargetException ite) {
                    throw propagate(ite.getCause() != null ? ite.getCause() : ite);
                } catch (Throwable rethrow) {
                    throw propagate(rethrow);
                }
            }
        }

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
        public String listenerName() {
            return method.getDeclaringClass().getName() + "#" + method.getName();
        }
    }
}
