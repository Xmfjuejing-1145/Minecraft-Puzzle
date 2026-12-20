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
package dev.architectury.impl;

import dev.architectury.hooks.client.screen.ScreenAccess;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Architectury 13.0.8 style {@link ScreenAccess} view over a live {@link Screen} (upstream
 * delegates to access-widener mixins on {@code Screen}; this shim uses reflection against the
 * vanilla members instead, so no mixin is required):
 *
 * <ul>
 *   <li>{@code renderables} / {@code narratables} — private final fields on {@code Screen};</li>
 *   <li>{@code addRenderableWidget} / {@code addRenderableOnly} / {@code addWidget} — protected
 *       methods on {@code Screen}.</li>
 * </ul>
 *
 * <p>The reflective lookup walks the concrete screen class hierarchy first (overrides win), then
 * {@code Screen} itself.</p>
 */
public final class ScreenAccessImpl implements ScreenAccess {

    private final Screen screen;

    public ScreenAccessImpl(Screen screen) {
        this.screen = screen;
    }

    @Override
    public Screen getScreen() {
        return screen;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<NarratableEntry> getNarratables() {
        Object value = readField(screen, "narratables");
        return value instanceof List<?> list ? (List<NarratableEntry>) list : List.of();
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<Renderable> getRenderables() {
        Object value = readField(screen, "renderables");
        return value instanceof List<?> list ? (List<Renderable>) list : List.of();
    }

    @Override
    public <T extends AbstractWidget & Renderable & NarratableEntry> T addRenderableWidget(T widget) {
        return invokeAdder("addRenderableWidget", widget);
    }

    @Override
    public <T extends Renderable> T addRenderableOnly(T renderable) {
        return invokeAdder("addRenderableOnly", renderable);
    }

    @Override
    public <T extends GuiEventListener & NarratableEntry> T addWidget(T widget) {
        return invokeAdder("addWidget", widget);
    }

    @SuppressWarnings("unchecked")
    private <T> T invokeAdder(String name, T argument) {
        if (screen == null) {
            throw new IllegalStateException("ScreenAccessImpl has no screen for " + name);
        }
        for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (!method.getName().equals(name) || method.getParameterCount() != 1) {
                    continue;
                }
                Class<?> parameter = method.getParameterTypes()[0];
                if (!parameter.isInstance(argument)) {
                    continue;
                }
                try {
                    method.setAccessible(true);
                    return (T) method.invoke(screen, argument);
                } catch (ReflectiveOperationException failure) {
                    throw new IllegalStateException("Screen." + name + " invocation failed", failure);
                }
            }
        }
        throw new IllegalStateException("Screen method not found: " + name);
    }

    private static Object readField(Screen screen, String name) {
        if (screen == null) {
            return null;
        }
        for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(screen);
            } catch (NoSuchFieldException ignored) {
                // walk up
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Screen." + name + " read failed", failure);
            }
        }
        return null;
    }
}