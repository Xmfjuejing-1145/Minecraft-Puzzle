/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.registries;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.fml.event.IModBusEvent;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Forge's registry event: fired once per registry on every Forge mod's event bus. */
public class RegisterEvent extends Event implements IModBusEvent {

    private final ResourceKey<? extends Registry<?>> registryKey;
    private final Registry<?> vanillaRegistry;

    public RegisterEvent(ResourceKey<? extends Registry<?>> registryKey, Registry<?> vanillaRegistry) {
        this.registryKey = registryKey;
        this.vanillaRegistry = vanillaRegistry;
    }

    public ResourceKey<? extends Registry<?>> getRegistryKey() {
        return registryKey;
    }

    @SuppressWarnings("unchecked")
    public <T> Registry<T> getVanillaRegistry() {
        return (Registry<T>) vanillaRegistry;
    }

    public <T> void register(ResourceKey<? extends Registry<T>> key, ResourceLocation id,
                             Supplier<T> supplier) {
        register(key, helper -> helper.register(id, supplier.get()));
    }

    @SuppressWarnings("unchecked")
    public <T> void register(ResourceKey<? extends Registry<T>> key, Consumer<RegisterHelper<T>> consumer) {
        Registry<?> target = vanillaRegistry;
        if (key == null || registryKey == null || !key.location().equals(registryKey.location())) {
            target = key == null ? null
                    : (Registry<?>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key.location());
            if (target == null) {
                return;
            }
        }
        consumer.accept(new Helper<>((Registry<T>) target));
    }

    public interface RegisterHelper<T> {

        default void register(String name, T value) {
            register(ResourceLocation.parse(name), value);
        }

        default void register(ResourceKey<T> key, T value) {
            register(key.location(), value);
        }

        void register(ResourceLocation id, T value);
    }

    private record Helper<T>(Registry<T> registry) implements RegisterHelper<T> {

        @Override
        public void register(ResourceLocation id, T value) {
            if (Boolean.getBoolean("puzzle.debug.registry")) {
                System.out.println("[Puzzle] forge reg " + registry.key().location() + " <- " + id);
            }
            Registry.register(registry, id, value);
        }
    }
}