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
package dev.architectury.utils.value;

import it.unimi.dsi.fastutil.floats.FloatConsumer;

/**
 * Architectury mutable float value (13.0.8 shape).
 */
public interface FloatValue extends Value<Float>, FloatSupplier, FloatConsumer {

    @Override
    default Float get() {
        return getAsFloat();
    }
}