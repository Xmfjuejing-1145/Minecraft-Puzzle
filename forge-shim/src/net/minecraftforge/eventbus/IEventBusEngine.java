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
 * Bus engine SPI mirrored after {@code net.minecraftforge.eventbus.IEventBusEngine} in
 * {@code eventbus-6.2.33.jar} (shapes verified with {@code javap}).
 *
 * <p>The reference engine inspects subscriber class bytes through the ModLauncher class-transform
 * pipeline and generates ASM event dispatchers. This runtime has no such bytecode-transform
 * pipeline, so the shim engine performs classification only; {@link #processClass(ClassNode, Type)}
 * leaves the node untouched and reports no transformation.</p>
 */
public interface IEventBusEngine {

    /**
     * Processes the ASM class node for the given event type. Returns the ModLauncher process flags
     * the reference engine reports ({@code 0} = no change) when the class was not transformed.
     */
    int processClass(ClassNode node, Type type);

    /** Whether this engine accepts classes that live outside the vanilla namespace. */
    boolean handlesClass(Type type);

    /** Whether an ASM dispatcher for the given type is already pending in this runtime. */
    boolean findASMEventDispatcher(Type type);
}
