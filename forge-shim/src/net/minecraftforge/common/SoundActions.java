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

/**
 * Well-known fluid sound actions (Forge 1.21.1 {@code SoundActions}).
 */
public final class SoundActions {

    /** Bucket filled from a fluid source. */
    public static final SoundAction BUCKET_FILL = SoundAction.get("bucket_fill");

    /** Bucket emptied into the world. */
    public static final SoundAction BUCKET_EMPTY = SoundAction.get("bucket_empty");

    /** Fluid vaporizes on placement (e.g. water into the Nether). */
    public static final SoundAction FLUID_VAPORIZE = SoundAction.get("fluid_vaporize");

    private SoundActions() {
    }
}
