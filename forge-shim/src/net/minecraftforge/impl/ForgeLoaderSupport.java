/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.lang.reflect.Constructor;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Creates a Forge mod instance with its own mod event bus (loaded by the game class loader). */
public final class ForgeLoaderSupport {

    private static final Set<IEventBus> MOD_BUSES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private ForgeLoaderSupport() {
    }

    /** Every Forge mod event bus created so far (mod buses only, not the shared game bus). */
    public static Set<IEventBus> allEventBuses() {
        Set<IEventBus> copy = Collections.newSetFromMap(new IdentityHashMap<>());
        copy.addAll(MOD_BUSES);
        return copy;
    }

    /** Registers {@code @Mod.EventBusSubscriber} classes that Forge would auto-subscribe. */
    public static void registerSubscribers(ClassLoader loader, String modId,
            java.util.List<String> names) {
        if (names == null || names.isEmpty()) {
            return;
        }
        ModContainer container = ModList.register(modId);
        IEventBus modBus = container.getEventBus();
        int registered = 0;
        for (String name : names) {
            try {
                Class<?> type = Class.forName(name, false, loader);
                if (type.isInterface()) {
                    continue;
                }
                boolean modBusListener = false;
                try {
                    Mod.EventBusSubscriber annotation = type.getAnnotation(Mod.EventBusSubscriber.class);
                    if (annotation != null) {
                        modBusListener = annotation.bus() == Mod.EventBusSubscriber.Bus.MOD;
                    }
                } catch (Throwable ignored) {
                }
                Object instance = null;
                try {
                    Constructor<?> constructor = type.getDeclaredConstructor();
                    constructor.setAccessible(true);
                    instance = constructor.newInstance();
                } catch (Throwable ignored) {
                    // static-only subscriber
                }
                if (modBusListener && modBus != null) {
                    attach(modBus, type, instance);
                } else {
                    attach(MinecraftForge.EVENT_BUS, type, instance);
                }
                registered++;
            } catch (Throwable failure) {
                System.out.println("[Puzzle] Forge subscriber " + name + " failed: " + failure);
            }
        }
        if (registered > 0) {
            System.out.println("[Puzzle] registered " + registered
                    + " Forge event subscriber class(es) for " + modId);
        }
    }

    private static void attach(IEventBus target, Class<?> type, Object instance) {
        if (instance != null) {
            target.register(instance);
        } else if (target instanceof EventBus eventBus) {
            eventBus.registerStatic(type);
        }
    }

    public static Object instantiate(String className, ClassLoader loader, String modId) throws Exception {
        Class<?> type = Class.forName(className, true, loader);
        if (Boolean.getBoolean("puzzle.debug.events")) {
            System.out.println("[Puzzle] forge instantiate " + className);
        }
        ModContainer container = ModList.register(modId);
        if (container.getEventBus() == null) {
            EventBus bus = new EventBus();
            container.setEventBus(bus);
            MOD_BUSES.add(bus);
        }
        IEventBus bus = container.getEventBus();
        FMLJavaModLoadingContext context = new FMLJavaModLoadingContext(container, bus);
        FMLJavaModLoadingContext.push(context);
        Object instance;
        try {
            instance = construct(type, container, bus, context);
        } finally {
            FMLJavaModLoadingContext.pop();
        }
        container.setMod(instance);
        // Client-only Forge mods are constructed during Minecraft.<init>, after the bootStrap-time
        // lifecycle driver already ran: deliver the pre-client lifecycle events to this late container.
        net.minecraftforge.fml.event.lifecycle.ForgeLifecycleDriver.fireLate(container);
        return instance;
    }

    private static Object construct(Class<?> type, ModContainer container, IEventBus bus,
                                    FMLJavaModLoadingContext context) throws Exception {
        for (Constructor<?> constructor : type.getConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            Object[] arguments = new Object[parameters.length];
            boolean supported = true;
            for (int i = 0; i < parameters.length; i++) {
                Class<?> parameter = parameters[i];
                if (IEventBus.class.isAssignableFrom(parameter)) {
                    arguments[i] = bus;
                } else if (ModContainer.class.isAssignableFrom(parameter)) {
                    arguments[i] = container;
                } else if (parameter.isInstance(context)) {
                    arguments[i] = context;
                } else if (parameter.getName().equals("net.minecraftforge.api.distmarker.Dist")) {
                    Class<?> dist = Class.forName(parameter.getName(), true,
                            parameter.getClassLoader());
                    arguments[i] = Enum.valueOf((Class) dist,
                            "client".equals(System.getProperty("puzzle.side"))
                                    ? "CLIENT" : "DEDICATED_SERVER");
                } else {
                    supported = false;
                    break;
                }
            }
            if (supported) {
                return constructor.newInstance(arguments);
            }
        }
        Constructor<?> noArg = type.getDeclaredConstructor();
        noArg.setAccessible(true);
        return noArg.newInstance();
    }
}