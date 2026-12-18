/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.registries;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Forge's {@code RegistryObject}: a lazy handle to an entry queued in a {@link DeferredRegister}. */
public final class RegistryObject<T> implements Supplier<T> {

    private final ResourceLocation id;
    private final ResourceKey<T> key;
    private final Supplier<? extends T> supplier;

    RegistryObject(ResourceLocation id, ResourceKey<T> key, Supplier<? extends T> supplier) {
        this.id = id;
        this.key = key;
        this.supplier = supplier;
    }

    @Override
    public T get() {
        return supplier.get();
    }

    public ResourceLocation getId() {
        return id;
    }

    public ResourceKey<T> getKey() {
        return key;
    }

    public boolean isPresent() {
        return get() != null;
    }

    public Stream<T> stream() {
        T value = get();
        return value == null ? Stream.empty() : Stream.of(value);
    }

    public void ifPresent(Consumer<? super T> consumer) {
        T value = get();
        if (value != null) {
            consumer.accept(value);
        }
    }

    public RegistryObject<T> filter(Predicate<? super T> predicate) {
        return this;
    }

    public <U> Optional<U> map(Function<? super T, ? extends U> mapper) {
        return Optional.ofNullable(get()).map(mapper);
    }

    public <U> Optional<U> flatMap(Function<? super T, ? extends Optional<? extends U>> mapper) {
        return Optional.ofNullable(get()).flatMap(mapper);
    }

    public <U> Supplier<U> lazyMap(Function<? super T, ? extends U> mapper) {
        return () -> get() == null ? null : mapper.apply(get());
    }

    public T orElse(T other) {
        T value = get();
        return value != null ? value : other;
    }

    public T orElseGet(Supplier<? extends T> other) {
        T value = get();
        return value != null ? value : other.get();
    }

    public <X extends Throwable> T orElseThrow(Supplier<? extends X> exceptionSupplier) throws X {
        T value = get();
        if (value == null) {
            throw exceptionSupplier.get();
        }
        return value;
    }

    public Optional<Holder<T>> getHolder() {
        return Optional.empty();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RegistryObject<?> object && id.equals(object.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}