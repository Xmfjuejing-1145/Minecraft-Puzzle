/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml.javafmlmod;

import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * Forge's javafml loading context: gives a mod access to its own event bus while it is being
 * constructed. {@link net.minecraftforge.impl.ForgeLoaderSupport} pushes a context per mod.
 */
public class FMLJavaModLoadingContext extends ModLoadingContext {

    private static final ThreadLocal<FMLJavaModLoadingContext> CURRENT = new ThreadLocal<>();

    private final ModContainer container;
    private final IEventBus modEventBus;

    public FMLJavaModLoadingContext(ModContainer container, IEventBus modEventBus) {
        super(container);
        this.container = container;
        this.modEventBus = modEventBus;
    }

    public static FMLJavaModLoadingContext get() {
        FMLJavaModLoadingContext context = CURRENT.get();
        return context != null ? context : new FMLJavaModLoadingContext(
                new ModContainer("puzzle-fallback", new EventBus()), new EventBus());
    }

    /** Makes {@code context} the current one on this thread (used while constructing a mod). */
    public static void push(FMLJavaModLoadingContext context) {
        CURRENT.set(context);
        ModLoadingContext.setActiveContainer(context.container);
    }

    public static void pop() {
        CURRENT.remove();
        ModLoadingContext.setActiveContainer(null);
    }

    public IEventBus getModEventBus() {
        return modEventBus;
    }

    @Override
    public ModContainer getContainer() {
        return container;
    }
}