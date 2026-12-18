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
import net.minecraft.tags.TagKey;
import net.minecraftforge.eventbus.api.IEventBus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/**
 * Forge's {@code DeferredRegister}. Entries are queued into the shared NeoForge deferred queue
 * (which is flushed inside vanilla's registry bootstrap window by the existing driver), so Forge
 * and NeoForge mods share one, well-tested registration path.
 */
public class DeferredRegister<T> {

    private final net.neoforged.neoforge.registries.DeferredRegister<T> delegate;
    private final ResourceKey<? extends Registry<T>> registryKey;
    private final String modid;
    private final List<RegistryObject<T>> objects = new ArrayList<>();

    private DeferredRegister(ResourceKey<? extends Registry<T>> registryKey, String modid) {
        this.registryKey = registryKey;
        this.modid = modid;
        this.delegate = net.neoforged.neoforge.registries.DeferredRegister.create(registryKey, modid);
    }

    public static <B> DeferredRegister<B> create(ResourceKey<? extends Registry<B>> registryKey, String modid) {
        return new DeferredRegister<>(registryKey, modid);
    }

    public static <B> DeferredRegister<B> create(ResourceLocation registryName, String modid) {
        @SuppressWarnings("unchecked")
        ResourceKey<? extends Registry<B>> key = (ResourceKey<? extends Registry<B>>) (ResourceKey<?>)
                ResourceKey.createRegistryKey(registryName);
        return new DeferredRegister<>(key, modid);
    }

    public static <B> DeferredRegister<B> create(IForgeRegistry<B> registry, String modid) {
        return new DeferredRegister<>(registry.getRegistryKey(), modid);
    }

    public <I extends T> RegistryObject<I> register(String name, Supplier<? extends I> supplier) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(modid, name);
        // The NeoForge queue stores a DeferredHolder; RegistryObject delegates to it.
        net.neoforged.neoforge.registries.DeferredHolder<T, I> holder = registerHolder(name, supplier);
        @SuppressWarnings("unchecked")
        ResourceKey<I> key = (ResourceKey<I>) (ResourceKey<?>) ResourceKey.create(registryKey, id);
        RegistryObject<I> object = new RegistryObject<I>(id, key, holder);
        @SuppressWarnings("unchecked")
        RegistryObject<T> widened = (RegistryObject<T>) object;
        objects.add(widened);
        return object;
    }

    @SuppressWarnings("unchecked")
    private <I extends T> net.neoforged.neoforge.registries.DeferredHolder<T, I> registerHolder(
            String name, Supplier<? extends I> supplier) {
        return (net.neoforged.neoforge.registries.DeferredHolder<T, I>) (Object)
                delegate.register(name, supplier);
    }

    /** Marks this register as listening on {@code bus}; flushing is central, so this is a no-op. */
    public void register(IEventBus bus) {
    }

    public Collection<RegistryObject<T>> getEntries() {
        return java.util.Collections.unmodifiableList(objects);
    }

    public ResourceKey<? extends Registry<T>> getRegistryKey() {
        return registryKey;
    }

    public ResourceLocation getRegistryName() {
        return registryKey.location();
    }

    public TagKey<T> createTagKey(String name) {
        return TagKey.create(registryKey, ResourceLocation.fromNamespaceAndPath(modid, name));
    }

    public TagKey<T> createTagKey(ResourceLocation id) {
        return TagKey.create(registryKey, id);
    }
}