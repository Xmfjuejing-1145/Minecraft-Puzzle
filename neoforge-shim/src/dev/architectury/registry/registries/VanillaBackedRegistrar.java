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
package dev.architectury.registry.registries;

import dev.puzzle.platform.forge.family.registry.RegistryService;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.minecraftforge.registries.ForgeRegistryBridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Vanilla-backed {@link Registrar}: resolves entries through the shared family {@code RegistryService}
 * (STAGED→land→freeze path) and falls back to the vanilla registry.
 *
 * <p>Registration, lookup, id/raw-id/holder access are real. Deferred-entry listener firing is
 * wired through {@link LandingReplay}: a listener registered before its entry resolved is kept
 * pending and replayed when the family {@code RegistryService} lands the entry (round14-A).</p>
 *
 * @param <T> registered value type
 */
final class VanillaBackedRegistrar<T> implements Registrar<T> {

    private final RegistrarManager manager;
    private final ResourceKey<Registry<T>> registryKey;
    private final Map<ResourceLocation, List<Consumer<T>>> listeners = new ConcurrentHashMap<>();
    private Registry<T> cachedRegistry;

    VanillaBackedRegistrar(RegistrarManager manager, ResourceKey<Registry<T>> registryKey) {
        this.manager = manager;
        this.registryKey = registryKey;
        LandingReplay.track(this);
    }

    @Override
    public RegistrySupplier<T> delegate(ResourceLocation id) {
        ResourceKey<T> entryKey = ResourceKey.create(registryKey, id);
        return new RegistrySupplier.HolderBacked<>(manager, this, registryKey.location(), id, entryKey);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <R extends T> RegistrySupplier<R> wrap(R value) {
        ResourceLocation found = getId(value);
        ResourceLocation id = found != null
                ? found
                : ResourceLocation.fromNamespaceAndPath(manager.getModId(),
                        "wrapped_" + Integer.toHexString(System.identityHashCode(value)));
        ResourceKey<R> entryKey = ResourceKey.create((ResourceKey) registryKey, id);
        return new RegistrySupplier.HolderBacked<>(manager, (Registrar<R>) this,
                registryKey.location(), id, entryKey, value);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <R extends T> RegistrySupplier<R> register(ResourceLocation id, Supplier<R> supplier) {
        ForgeRegistryBridge.service().stage(serviceKey(), id.toString(), supplier);
        return (RegistrySupplier<R>) delegate(id);
    }

    @Override
    public ResourceLocation getId(T value) {
        Registry<T> registry = registry();
        return registry == null || value == null ? null : registry.getKey(value);
    }

    @Override
    public int getRawId(T value) {
        Registry<T> registry = registry();
        return registry == null || value == null ? -1 : registry.getId(value);
    }

    @Override
    public Optional<ResourceKey<T>> getKey(T value) {
        ResourceLocation location = getId(value);
        return location == null ? Optional.empty() : Optional.of(ResourceKey.create(registryKey, location));
    }

    @Override
    public T get(ResourceLocation id) {
        Optional<Object> staged = ForgeRegistryBridge.service().value(serviceKey(), id.toString());
        if (staged.isPresent()) {
            @SuppressWarnings("unchecked")
            T value = (T) staged.get();
            return value;
        }
        RegistryService<Object> service = ForgeRegistryBridge.service();
        if (service.isStaged(serviceKey(), id.toString()) && !service.isPresent(serviceKey(), id.toString())) {
            // Staged but not landed: do not fall back to the vanilla registry default (air for items).
            return null;
        }
        Registry<T> registry = registry();
        return registry == null ? null : registry.get(id);
    }

    @Override
    public T byRawId(int rawId) {
        Registry<T> registry = registry();
        return registry == null ? null : registry.byId(rawId);
    }

    @Override
    public boolean contains(ResourceLocation id) {
        Registry<T> registry = registry();
        return (registry != null && registry.containsKey(id))
                || ForgeRegistryBridge.service().isPresent(serviceKey(), id.toString())
                || ForgeRegistryBridge.service().isStaged(serviceKey(), id.toString());
    }

    @Override
    public boolean containsValue(T value) {
        return value != null && getId(value) != null;
    }

    @Override
    public Set<ResourceLocation> getIds() {
        Registry<T> registry = registry();
        return registry == null ? Set.of() : registry.keySet();
    }

    @Override
    public Set<Map.Entry<ResourceKey<T>, T>> entrySet() {
        Registry<T> registry = registry();
        return registry == null ? Set.of() : registry.entrySet();
    }

    @Override
    public ResourceKey<? extends Registry<T>> key() {
        return registryKey;
    }

    @Override
    public Holder<T> getHolder(ResourceKey<T> key) {
        Registry<T> registry = registry();
        return registry == null ? null : registry.getHolder(key).orElse(null);
    }

    @Override
    public void listen(ResourceLocation id, Consumer<T> consumer) {
        if (id == null || consumer == null) {
            return;
        }
        // Make sure family landings route through the replay wrapper before checking for a value.
        LandingReplay.track(this);
        String key = id.toString();
        RegistryService<Object> service = ForgeRegistryBridge.service();
        if (isPendingStage(service, key)) {
            // Staged but not landed yet: hold the listener and replay it when the family service
            // lands the entry. (Deliberately do not fall back to get(id): the vanilla registry's
            // get(ResourceLocation) returns the registry default — air for items — for unknown ids.)
            listeners.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(consumer);
            // Close the race with a landing that completed between the check and the insertion.
            service = ForgeRegistryBridge.service();
            if (!isPendingStage(service, key) && service.isPresent(serviceKey(), key)) {
                T landed = get(id);
                if (landed != null) {
                    firePending(id, landed);
                }
            }
            return;
        }
        T value = get(id);
        if (value != null) {
            consumer.accept(value);
            return;
        }
        listeners.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(consumer);
    }

    private boolean isPendingStage(RegistryService<Object> service, String id) {
        return service.isStaged(serviceKey(), id) && !service.isPresent(serviceKey(), id);
    }

    private void firePending(ResourceLocation id, T value) {
        List<Consumer<T>> pending = listeners.remove(id);
        if (pending == null || pending.isEmpty()) {
            return;
        }
        for (Consumer<T> listener : pending) {
            listener.accept(value);
        }
    }

    /**
     * Landing replay callback from {@link LandingReplay}: the family service landed
     * {@code registryKey#id} with {@code value}. Fires (and clears) any pending listeners of this
     * registrar for that entry.
     */
    void onLanded(String landedRegistryKey, String landedId, Object value) {
        if (!serviceKey().equals(landedRegistryKey) || value == null) {
            return;
        }
        ResourceLocation id;
        try {
            id = ResourceLocation.parse(landedId);
        } catch (RuntimeException malformed) {
            return;
        }
        @SuppressWarnings("unchecked")
        T typed = (T) value;
        firePending(id, typed);
    }

    @Override
    public java.util.Iterator<T> iterator() {
        List<T> values = new ArrayList<>();
        for (Map.Entry<ResourceKey<T>, T> entry : entrySet()) {
            values.add(entry.getValue());
        }
        return values.iterator();
    }

    private String serviceKey() {
        return registryKey.location().toString();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Registry<T> registry() {
        if (cachedRegistry != null) {
            return cachedRegistry;
        }
        Registry registry = BuiltInRegistries.REGISTRY.get((ResourceKey) registryKey);
        if (registry == null) {
            registry = NeoForgeRegistries.byId(registryKey.location());
        }
        cachedRegistry = (Registry<T>) registry;
        return cachedRegistry;
    }
}
