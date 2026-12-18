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
        List<Map.Entry<ResourceKey<Registry<?>>, ? extends Registry<?>>> ordered =
                new ArrayList<>(((Registry<Registry<?>>) BuiltInRegistries.REGISTRY).entrySet());
        ordered.sort(Comparator.comparingInt(entry -> rank(entry.getKey())));
        int registries = 0;
        int delivered = 0;
        for (Map.Entry<ResourceKey<Registry<?>>, ? extends Registry<?>> entry : ordered) {
            registries++;
            RegisterEvent event = new RegisterEvent(entry.getKey(), entry.getValue());
            for (IEventBus bus : ForgeLoaderSupport.allEventBuses()) {
                try {
                    bus.post(event);
                    delivered++;
                } catch (Throwable failure) {
                    System.err.println("[Puzzle] forge register event for " + entry.getKey().location()
                            + " failed: " + failure);
                }
            }
        }
        System.out.println("[Puzzle] fired forge register events for " + registries
                + " registr" + (registries == 1 ? "y" : "ies") + " (" + delivered + " deliveries)");
    }
}