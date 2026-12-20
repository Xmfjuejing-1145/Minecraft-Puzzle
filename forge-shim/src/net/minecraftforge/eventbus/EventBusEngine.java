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

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;

/**
 * Default {@link IEventBusEngine} implementation, mirrored after
 * {@code net.minecraftforge.eventbus.EventBusEngine} in {@code eventbus-6.2.33.jar} (classification
 * rules verified with {@code javap -c}).
 *
 * <p>The reference engine drives {@code EventSubclassTransformer} / {@code EventAccessTransformer}
 * through ModLauncher and generates ASM dispatchers. The Puzzle runtime has no class-transform
 * pipeline, so this engine performs the same class classification but leaves every class node
 * untouched; the reflective listener factory covers subscriber dispatch instead.</p>
 */
public final class EventBusEngine implements IEventBusEngine {

    /** Event superclass name, matching the reference {@code EVENT_CLASS} constant. */
    public static final String EVENT_CLASS = "net.minecraftforge.eventbus.api.Event";

    @Override
    public int processClass(ClassNode node, Type type) {
        // No ASM transformation in this runtime: report that the node was left unchanged.
        return 0;
    }

    @Override
    public boolean handlesClass(Type type) {
        String name = type.getClassName();
        if (name.startsWith("com.mojang.") || name.startsWith("net.minecraft.")) {
            return false;
        }
        return name.indexOf('.') != -1;
    }

    @Override
    public boolean findASMEventDispatcher(Type type) {
        // No pending generated dispatchers exist in this runtime.
        return false;
    }
}
