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

/**
 * Named listener wrapper, mirrored after {@code net.minecraftforge.eventbus.NamedEventListener} in
 * {@code eventbus-6.2.33.jar} (verified with {@code javap}): the delegate receives the event, while
 * {@link #listenerName()} reports the explicit name supplied at construction.
 */
public final class NamedEventListener implements IEventListener {

    private final IEventListener wrap;
    private final String name;

    public NamedEventListener(IEventListener wrap, String name) {
        this.wrap = wrap;
        this.name = name;
    }

    @Override
    public void invoke(Event event) {
        wrap.invoke(event);
    }

    @Override
    public String listenerName() {
        return name;
    }
}
