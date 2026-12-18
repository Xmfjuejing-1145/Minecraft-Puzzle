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

    /** Client setup, fired together with the NeoForge client setup hook. */
    public static synchronized void postClientSetup() {
        if (clientSetupDone) {
            return;
        }
        clientSetupDone = true;
        postEach(container -> new FMLClientSetupEvent(container));
        postEach(container -> new FMLLoadCompleteEvent(container));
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