/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegisterEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Fires Forge's {@link RegisterEvent} once per built-in registry on every Forge mod bus, the same
 * way the NeoForge {@code RegisterEventDriver} does for NeoForge mods.
 */
public final class ForgeRegisterEventDriver {

    /** Buses that already received a full RegisterEvent pass. */
    private static final java.util.Set<IEventBus> DELIVERED =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    private ForgeRegisterEventDriver() {
    }

    private static int rank(ResourceKey<Registry<?>> key) {
        String path = key.location().getPath();
        return switch (path) {
            case "data_component_type" -> 0;
            case "attribute" -> 1;
            case "fluid" -> 2;
            case "armor_material" -> 3;
            case "block" -> 4;
            case "block_entity_type" -> 5;
            case "item" -> 6;
            default -> 7;
        };
    }

    @SuppressWarnings("unchecked")
    public static void fire() {
        if (ForgeLoaderSupport.allEventBuses().isEmpty()) {
            return;
        }
        System.out.println("[Puzzle] forge register event driver: start");
        deliver(new ArrayList<>(ForgeLoaderSupport.allEventBuses()), "");
    }

    /**
     * Delivers RegisterEvent to Forge mod buses created after the main pass — the client constructs
     * every Forge mod during {@code Minecraft.<init>} (see {@code ModLoaderImpl.initializeClient}),
     * long after the registry bootstrap.
     */
    public static void fireForLateBuses() {
        List<IEventBus> pending = new ArrayList<>();
        for (IEventBus bus : ForgeLoaderSupport.allEventBuses()) {
            if (!DELIVERED.contains(bus)) {
                pending.add(bus);
            }
        }
        if (pending.isEmpty()) {
            return;
        }
        System.out.println("[Puzzle] forge register event driver: late pass for " + pending.size()
                + " mod bus(es)");
        deliver(pending, " (late)");
    }

    @SuppressWarnings("unchecked")
    private static void deliver(List<IEventBus> buses, String label) {
        List<Map.Entry<ResourceKey<Registry<?>>, ? extends Registry<?>>> ordered =
                new ArrayList<>(((Registry<Registry<?>>) BuiltInRegistries.REGISTRY).entrySet());
        ordered.sort(Comparator.comparingInt(entry -> rank(entry.getKey())));
        int registries = 0;
        int delivered = 0;
        for (Map.Entry<ResourceKey<Registry<?>>, ? extends Registry<?>> entry : ordered) {
            registries++;
            RegisterEvent event = new RegisterEvent(entry.getKey(), entry.getValue());
            for (IEventBus bus : buses) {
                try {
                    bus.post(event);
                    delivered++;
                } catch (Throwable failure) {
                    System.err.println("[Puzzle] forge register event for " + entry.getKey().location()
                            + " failed: " + failure);
                }
            }
        }
        for (IEventBus bus : buses) {
            DELIVERED.add(bus);
        }
        System.out.println("[Puzzle] fired forge register events" + label + " for " + registries
                + " registr" + (registries == 1 ? "y" : "ies") + " (" + delivered + " deliveries)");
    }
}