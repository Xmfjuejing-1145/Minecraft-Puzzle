/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml.event.lifecycle;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;

/**
 * Fires Forge's FML lifecycle events on every Forge mod's own bus (the counterpart of the NeoForge
 * {@code LifecycleEventDriver}).
 */
public final class ForgeLifecycleDriver {

    private static boolean fired;

    private ForgeLifecycleDriver() {
    }

    public static synchronized void fire() {
        if (fired) {
            return;
        }
        fired = true;
        boolean client = "client".equals(System.getProperty("puzzle.side"));
        loadConfigs(null);
        postEach(container -> new FMLCommonSetupEvent(container));
        postEach(container -> new InterModEnqueueEvent(container));
        postEach(container -> new InterModProcessEvent(container));
        if (!client) {
            postEach(container -> new FMLDedicatedServerSetupEvent(container));
            postEach(container -> new FMLLoadCompleteEvent(container));
        }
        System.out.println("[Puzzle] fired forge lifecycle events (" + (client ? "client" : "server") + ")");
    }

    private static boolean clientSetupDone;

    /**
     * Delivers the setup-stage lifecycle events to a container that was created after the main
     * {@link #fire()} pass (client-only Forge mods are constructed during {@code Minecraft.<init>}).
     * No-op for containers that already existed when {@link #fire()} ran.
     */
    public static synchronized void fireLate(ModContainer container) {
        if (!fired || clientSetupDone || container == null || container.getEventBus() == null) {
            return;
        }
        loadConfigs(container);
        postOne(container, FMLCommonSetupEvent::new);
        postOne(container, InterModEnqueueEvent::new);
        postOne(container, InterModProcessEvent::new);
        System.out.println("[Puzzle] fired late forge lifecycle events for " + container.getModId());
    }

    /**
     * Loads registered {@code ForgeConfigSpec}s right before the common setup window so mods see
     * their config values (and receive {@code ModConfigEvent.Loading}) before FMLCommonSetupEvent.
     */
    private static void loadConfigs(ModContainer only) {
        try {
            if (only == null) {
                net.minecraftforge.impl.ForgeConfigRegistry.loadAll();
            } else {
                net.minecraftforge.impl.ForgeConfigRegistry.loadFor(only);
            }
        } catch (Throwable failure) {
            System.err.println("[Puzzle] forge config loading failed: " + failure);
        }
    }

    private static void postOne(ModContainer container,
                                java.util.function.Function<ModContainer, ModLifecycleEvent> factory) {
        ModLifecycleEvent event = factory.apply(container);
        try {
            container.getEventBus().post(event);
        } catch (Throwable failure) {
            System.err.println("[Puzzle] forge " + event.getClass().getSimpleName()
                    + " failed for " + container.getModId() + ": " + failure);
        }
    }

    /** Client setup, fired together with the NeoForge client setup hook. */
    public static synchronized void postClientSetup() {
        if (clientSetupDone) {
            return;
        }
        clientSetupDone = true;
        try {
            net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
            net.minecraft.client.Options options = minecraft == null ? null : minecraft.options;
            // Forge fires RegisterKeyMappingsEvent while the client options are assembled; in Puzzle
            // that window is the client setup hook, before FMLClientSetupEvent.
            int keyEvents = postEventEach(container -> new net.minecraftforge.client.event.RegisterKeyMappingsEvent(options));
            if (Boolean.getBoolean("puzzle.debug.events") || Boolean.getBoolean("puzzle.debug.forge")) {
                System.out.println("[Puzzle] forge RegisterKeyMappingsEvent posted to " + keyEvents + " mod bus(es)");
            }
        } catch (Throwable failure) {
            System.err.println("[Puzzle] forge RegisterKeyMappingsEvent failed: " + failure);
        }
        postEach(container -> new FMLClientSetupEvent(container));
        postEach(container -> new FMLLoadCompleteEvent(container));
    }

    /** Posts an arbitrary (non-lifecycle) event to every Forge mod bus. */
    public static int postEventEach(java.util.function.Function<ModContainer,
            ? extends net.minecraftforge.eventbus.api.Event> factory) {
        int posted = 0;
        for (ModContainer container : ModList.get().getMods()) {
            IEventBus bus = container.getEventBus();
            if (bus == null) {
                continue;
            }
            net.minecraftforge.eventbus.api.Event event = factory.apply(container);
            try {
                bus.post(event);
                posted++;
            } catch (Throwable failure) {
                System.err.println("[Puzzle] forge " + event.getClass().getSimpleName()
                        + " failed for " + container.getModId() + ": " + failure);
            }
        }
        return posted;
    }

    private static void postEach(java.util.function.Function<ModContainer, ModLifecycleEvent> factory) {
        for (ModContainer container : ModList.get().getMods()) {
            IEventBus bus = container.getEventBus();
            if (bus == null) {
                continue;
            }
            ModLifecycleEvent event = factory.apply(container);
            try {
                bus.post(event);
            } catch (Throwable failure) {
                System.err.println("[Puzzle] forge " + event.getClass().getSimpleName()
                        + " failed for " + container.getModId() + ": " + failure);
            }
        }
    }
}