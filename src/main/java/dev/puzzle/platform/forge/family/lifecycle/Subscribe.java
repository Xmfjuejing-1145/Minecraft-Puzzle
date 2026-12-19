/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.platform.forge.family.lifecycle;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a single-parameter method as an event handler for {@link EventBus#registerAnnotated(Object)}.
 * Shape mirrors Forge's {@code @SubscribeEvent} (priority + receive-cancelled flag);
 * {@link EventBus} also recognises the platform annotations by name
 * ({@code net.minecraftforge.eventbus.api.SubscribeEvent} / {@code net.neoforged.bus.api.SubscribeEvent})
 * without taking a compile-time dependency on them.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Subscribe {

    /** Dispatch priority; higher weights run first (HIGHEST first, MONITOR last). */
    EventPriority priority() default EventPriority.NORMAL;

    /** Whether the handler still receives events after another handler canceled them. */
    boolean receiveCancelled() default false;
}