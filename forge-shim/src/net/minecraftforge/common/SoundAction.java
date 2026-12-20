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
package net.minecraftforge.common;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Identifier for a fluid-related sound action (Forge 1.21.1 {@code SoundAction}).
 *
 * <p>Actions are interned by name: {@link #get(String)} returns the shared instance for a name,
 * creating it on first lookup. The well-known actions are declared in {@link SoundActions}.
 */
public final class SoundAction {

    private static final Map<String, SoundAction> ACTIONS = new LinkedHashMap<>();

    private final String name;

    private SoundAction(String name) {
        this.name = name;
    }

    /** The shared action for {@code name}, created on first request. */
    public static SoundAction get(String name) {
        return ACTIONS.computeIfAbsent(name, SoundAction::new);
    }

    /** Action name. */
    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }
}
