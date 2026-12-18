/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml.event.lifecycle;

import net.minecraftforge.fml.ModContainer;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Lifecycle event whose work can be queued (run inline here; the loader is single-threaded). */
public class ParallelDispatchEvent extends ModLifecycleEvent {

    public ParallelDispatchEvent(ModContainer container) {
        super(container);
    }

    public CompletableFuture<Void> enqueueWork(Runnable runnable) {
        runnable.run();
        return CompletableFuture.completedFuture(null);
    }

    public <T> CompletableFuture<T> enqueueWork(Supplier<T> supplier) {
        return CompletableFuture.completedFuture(supplier.get());
    }
}