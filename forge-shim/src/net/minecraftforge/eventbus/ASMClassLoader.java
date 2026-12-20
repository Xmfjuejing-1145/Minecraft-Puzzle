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

/**
 * Child class loader that owns the ASM-generated listener wrapper classes, mirrored after the
 * package-private {@code ClassLoaderFactory$ASMClassLoader} in {@code eventbus-6.2.33.jar}
 * (verified with {@code javap}).
 *
 * <p>Each wrapper is defined in a loader whose parent is the subscriber class's own loader, so
 * the {@code CHECKCAST} against the subscriber type and the {@code IEventListener} superinterface
 * resolve through that loader's delegation chain. Unlike the reference, the Puzzle runtime has no
 * ModLauncher class-transform pipeline, so the generated wrapper is defined straight from the ASM
 * {@code ClassWriter} bytecode here rather than handed to a transformer.</p>
 */
final class ASMClassLoader extends ClassLoader {

    ASMClassLoader(ClassLoader parent) {
        super(parent != null ? parent : IEventListener.class.getClassLoader());
    }

    /** Defines one generated wrapper class from its raw class bytes. */
    Class<?> define(String binaryName, byte[] bytes) {
        return defineClass(binaryName, bytes, 0, bytes.length);
    }
}
