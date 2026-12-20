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
package net.minecraftforge.impl;

import dev.puzzle.kernel.ClientOnlyClassGuard;
import dev.puzzle.kernel.TransformSide;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

import java.io.InputStream;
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
                ModList.scanModClass(modId, type);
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

    private static boolean isDedicatedServerSide() {
        return TransformSide.current() == TransformSide.DEDICATED_SERVER;
    }

    /** Reads raw class bytes through the loader without defining the class. */
    private static byte[] readRawBytes(ClassLoader loader, String dottedName) {
        String resource = dottedName.replace('.', '/') + ".class";
        try (InputStream in = loader.getResourceAsStream(resource)) {
            return in == null ? null : in.readAllBytes();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Faithful loadability probe: the type must actually define through the loader, not merely ship a resource entry. */
    private static boolean resourcePresent(ClassLoader loader, String internalName) {
        try {
            Class.forName(internalName.replace('/', '.'), false, loader);
            return true;
        } catch (Throwable absent) {
            return false;
        }
    }

    public static Object instantiate(String className, ClassLoader loader, String modId) throws Exception {
        if (isDedicatedServerSide()) {
            byte[] raw = readRawBytes(loader, className);
            if (raw != null) {
                ClientOnlyClassGuard.Analysis analysis = ClientOnlyClassGuard.analyze(
                        className.replace('.', '/'), raw,
                        internal -> readRawBytes(loader, internal.replace('/', '.')),
                        internal -> resourcePresent(loader, internal));
                if (analysis.clientOnly()) {
                    // The mod entrypoint reaches an absent vanilla client type; real Forge would not
                    // construct a client-only mod on a dedicated server. Skip construction here and
                    // record the reason instead of letting the reflective load blow up mid-bootstrap.
                    System.out.println("[Puzzle] forge mod " + modId + " client-only entrypoint " + className
                            + " skipped on dedicated server: " + analysis.reason());
                    registerContainer(modId);
                    return null;
                }
            }
        }
        Class<?> type;
        Object instance;
        ModContainer container = registerContainer(modId);
        IEventBus bus = container.getEventBus();
        FMLJavaModLoadingContext context = new FMLJavaModLoadingContext(container, bus);
        FMLJavaModLoadingContext.push(context);
        try {
            type = Class.forName(className, true, loader);
            if (Boolean.getBoolean("puzzle.debug.events")) {
                System.out.println("[Puzzle] forge instantiate " + className);
            }
            instance = construct(type, container, bus, context);
        } catch (Throwable failure) {
            // A client-only entrypoint can still slip past the pre-load guard when its client types
            // ship in the game jar but a mod-local client screen fails to link here. Reclassify that
            // as a dedicated-server skip instead of a sample-level mod failure; anything else is
            // rethrown so a real server-side defect is still reported.
            String reason = ClientOnlyClassGuard.clientOnlyFailureReason(failure);
            if (reason == null) {
                if (failure instanceof Exception exception) {
                    throw exception;
                }
                if (failure instanceof Error error) {
                    throw error;
                }
                throw new RuntimeException(failure);
            }
            System.out.println("[Puzzle] forge mod " + modId + " client-only entrypoint " + className
                    + " skipped on dedicated server: " + reason);
            return null;
        } finally {
            FMLJavaModLoadingContext.pop();
        }
        container.setMod(instance);
        // Reflection-discover the mod class and its @SubscribeEvent methods into the scan-data sets.
        ModList.scanModClass(modId, type);
        // Client-only Forge mods are constructed during Minecraft.<init>, after the bootStrap-time
        // lifecycle driver already ran: deliver the pre-client lifecycle events to this late container.
        net.minecraftforge.fml.event.lifecycle.ForgeLifecycleDriver.fireLate(container);
        return instance;
    }

    /** Registers the mod container and ensures a mod event bus exists; returns the container. */
    private static ModContainer registerContainer(String modId) {
        ModContainer container = ModList.register(modId);
        if (container.getEventBus() == null) {
            EventBus bus = new EventBus();
            container.setEventBus(bus);
            MOD_BUSES.add(bus);
        }
        return container;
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
