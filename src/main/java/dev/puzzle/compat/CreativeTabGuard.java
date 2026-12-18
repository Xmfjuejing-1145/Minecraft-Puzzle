/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.compat;

import java.lang.reflect.Method;

/** Keeps one mod's unresolved entries from taking the whole creative screen down. */
public final class CreativeTabGuard {

    private static volatile ClassLoader gameLoader;

    private CreativeTabGuard() {
    }

    private static String nameOf(Object tab) {
        try {
            Object name = tab.getClass().getMethod("getDisplayName").invoke(tab);
            if (name != null) {
                try {
                    return name.getClass().getMethod("getString").invoke(name) + " " + tab;
                } catch (Throwable ignored) {
                }
            }
            return String.valueOf(name) + " " + tab;
        } catch (Throwable failure) {
            return String.valueOf(tab);
        }
    }

    public static void setGameLoader(ClassLoader loader) {
        gameLoader = loader;
    }

    /** Builds one creative tab, keeping a broken mod tab from taking the whole screen down. */
    public static void buildSafely(Object tab, Object flags) {
        try {
            java.lang.reflect.Method build = tab.getClass().getMethod("buildContents", flags.getClass());
            build.setAccessible(true);
            build.invoke(tab, flags);
        } catch (Throwable failure) {
            Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
            System.out.println("[Puzzle] creative tab skipped (" + nameOf(tab) + "): " + cause);
            if (Boolean.getBoolean("puzzle.debug.creative")) {
                StackTraceElement[] skipped = cause.getStackTrace();
                for (int i = 0; i < Math.min(4, skipped.length); i++) {
                    System.out.println("[Puzzle]   at " + skipped[i]);
                }
            }
            fillFromNamespace(tab);
        }
        fireContents(tab, flags);
        fillFromNamespaceIfEmpty(tab);
    }

    /**
     * Last-resort placeholder fill: when a mod tab generator aborts (usually because an entry was
     * never registered), expose that mod's own items instead of an empty page, so the tab is still
     * usable. Only items from the tab's namespace are used; vanilla tabs are never touched.
     */
    /**
     * Fills a modded tab that produced no items without throwing (registrate-style generators do
     * this when their entries are not tracked yet). Vanilla tabs are never touched.
     */
    private static void fillFromNamespaceIfEmpty(Object tab) {
        if (!isEmpty(tab)) {
            return;
        }
        fillFromNamespace(tab);
    }

    private static Object idOf(Object registry, Object value) throws Exception {
        Object optional = registry.getClass().getMethod("getResourceKey", Object.class).invoke(registry, value);
        if (optional instanceof java.util.Optional<?> opt && opt.isPresent()) {
            Object key = opt.get();
            return key.getClass().getMethod("location").invoke(key);
        }
        Object direct = registry.getClass().getMethod("getKey", Object.class).invoke(registry, value);
        return direct;
    }

    private static void debug(String message) {
        if (Boolean.getBoolean("puzzle.debug.creative")) {
            System.out.println("[Puzzle] creative " + message);
        }
    }

    private static boolean isEmpty(Object tab) {
        try {
            ClassLoader loader = tab.getClass().getClassLoader();
            Class<?> tabClass = Class.forName("net.minecraft.world.item.CreativeModeTab", false, loader);
            Object tabRegistry =
                    Class.forName("net.minecraft.core.registries.BuiltInRegistries", false, loader)
                            .getField("CREATIVE_MODE_TAB").get(null);
            Object id = idOf(tabRegistry, tab);
            if (id == null) {
                return false;
            }
            String namespace = (String) id.getClass().getMethod("getNamespace").invoke(id);
            if ("minecraft".equals(namespace)) {
                return false;
            }
            java.lang.reflect.Method items = tabClass.getMethod("getDisplayItems");
            java.util.Collection<?> list = (java.util.Collection<?>) items.invoke(tab);
            return list == null || list.isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void fillFromNamespace(Object tab) {
        try {
            ClassLoader loader = tab.getClass().getClassLoader();
            Class<?> registries = Class.forName("net.minecraft.core.registries.BuiltInRegistries", false, loader);
            Object tabRegistry = registries.getField("CREATIVE_MODE_TAB").get(null);
            Object itemRegistry = registries.getField("ITEM").get(null);
            Class<?> tabClass = Class.forName("net.minecraft.world.item.CreativeModeTab", false, loader);
            Class<?> itemClass = Class.forName("net.minecraft.world.item.Item", false, loader);
            Class<?> stackClass = Class.forName("net.minecraft.world.item.ItemStack", false, loader);

            Object id = idOf(tabRegistry, tab);
            if (id == null) {
                debug("no id for tab " + tab);
                return;
            }
            String namespace = (String) id.getClass().getMethod("getNamespace").invoke(id);
            if ("minecraft".equals(namespace)) {
                return;
            }
            // Tab ids do not always share the item namespace (create_connected vs createconnected),
            // so compare on the compact form as a secondary match.
            String compactNamespace = namespace.replace("_", "");

            java.lang.reflect.Field field = null;
            for (Class<?> c = tabClass; c != null && field == null; c = c.getSuperclass()) {
                try {
                    field = c.getDeclaredField("displayItems");
                } catch (NoSuchFieldException ignored) {
                }
            }
            if (field == null) {
                return;
            }
            field.setAccessible(true);

            Object air = Class.forName("net.minecraft.world.item.Items", false, loader).getField("AIR").get(null);
            java.lang.reflect.Method itemIdOf = itemRegistry.getClass().getMethod("getKey", Object.class);
            java.lang.reflect.Constructor<?> stackCtor = stackClass.getConstructor(itemClass);
            java.util.List<Object> items = new java.util.ArrayList<>();
            for (Object item : (Iterable<?>) itemRegistry) {
                if (item == air) {
                    continue;
                }
                Object itemId = itemIdOf.invoke(itemRegistry, item);
                if (itemId == null) {
                    continue;
                }
                String itemNamespace = (String) itemId.getClass().getMethod("getNamespace").invoke(itemId);
                if (namespace.equals(itemNamespace) || compactNamespace.equals(itemNamespace.replace("_", ""))) {
                    items.add(stackCtor.newInstance(item));
                    if (items.size() >= 400) {
                        break;
                    }
                }
            }
            if (!items.isEmpty()) {
                field.set(tab, items);
                System.out.println("[Puzzle] creative tab placeholder (" + namespace + "): " + items.size() + " item(s)");
            }
        } catch (Throwable ignored) {
        }
    }

    private static volatile boolean refreshed;

    /**
     * Rebuilds every creative tab once the world (and therefore the mod registries) is ready. Tabs
     * cache their item list on first open; NeoForge rebuilds them per event, so we drop the cache
     * and re-run each generator, firing the tab-contents event for the entries mods append there.
     */
    public static void refreshIfNeeded() {
        if (refreshed || gameLoader == null) {
            return;
        }
        // Delegate to the shim refresher: it also fires the NeoForge tab-contents event and fills
        // a placeholder for mod tabs whose own generator produced nothing. Running two different
        // refresh loops used to clear those placeholders right after they were written.
        try {
            Class<?> refresher = Class.forName(
                    "net.neoforged.neoforge.client.CreativeTabRefresher", true, gameLoader);
            refresher.getMethod("clearCachedContents").invoke(null);
            refreshed = true;
            return;
        } catch (Throwable ignored) {
        }
        try {
            Class<?> minecraftClass = Class.forName("net.minecraft.client.Minecraft", false, gameLoader);
            Object minecraft = minecraftClass.getMethod("getInstance").invoke(null);
            Object level = minecraftClass.getField("level").get(minecraft);
            if (level == null) {
                return;
            }
            Object features = level.getClass().getMethod("enabledFeatures").invoke(level);
            Object access = level.getClass().getMethod("registryAccess").invoke(level);
            Class<?> parameters = Class.forName(
                    "net.minecraft.world.item.CreativeModeTab$ItemDisplayParameters", true, gameLoader);
            Object params = parameters.getDeclaredConstructors()[0].newInstance(features, true, access);
            Class<?> registries = Class.forName(
                    "net.minecraft.core.registries.BuiltInRegistries", true, gameLoader);
            Object registry = registries.getField("CREATIVE_MODE_TAB").get(null);
            java.util.stream.Stream<?> stream =
                    (java.util.stream.Stream<?>) registry.getClass().getMethod("stream").invoke(registry);
            java.util.List<?> tabs = stream.toList();
            java.lang.reflect.Field displayItems = null;
            for (Object tab : tabs) {
                if (displayItems == null) {
                    displayItems = tab.getClass().getDeclaredField("displayItems");
                    displayItems.setAccessible(true);
                }
                displayItems.set(tab, null);
                buildSafely(tab, params);
                if (displayItems.get(tab) == null) {
                    displayItems.set(tab, new java.util.ArrayList<>());
                }
                if (Boolean.getBoolean("puzzle.debug.creative")) {
                    Object list = displayItems.get(tab);
                    int size = list instanceof java.util.Collection<?> c ? c.size() : -1;
                    System.out.println("[Puzzle] creative tab " + tab + " -> " + size);
                }
            }
            refreshed = true;
            System.out.println("[Puzzle] creative tabs refreshed: " + tabs.size());
        } catch (Throwable failure) {
            System.out.println("[Puzzle] creative tab refresh failed: " + failure);
        }
    }

    /** Fires the NeoForge tab-contents event so mods can append their own entries. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void fireContents(Object tab, Object flags) {
        ClassLoader loader = gameLoader;
        if (loader == null) {
            return;
        }
        try {
            java.util.Collection current =
                    (java.util.Collection) tab.getClass().getMethod("getDisplayItems").invoke(tab);
            java.util.List contents = new java.util.ArrayList(current);
            int before = contents.size();
            Object featureFlags = flags.getClass().getMethod("enabledFeatures").invoke(flags);
            Class<?> driver = Class.forName(
                    "net.neoforged.neoforge.event.CreativeTabContentsDriver", true, loader);
            java.lang.reflect.Method fire = null;
            for (java.lang.reflect.Method candidate : driver.getDeclaredMethods()) {
                if (candidate.getName().equals("fire") && candidate.getParameterCount() == 3) {
                    fire = candidate;
                    break;
                }
            }
            if (fire == null) {
                throw new NoSuchMethodException("CreativeTabContentsDriver.fire");
            }
            fire.setAccessible(true);
            fire.invoke(null, tab, featureFlags, contents);
            fireForgeContents(tab, flags, contents);
            if (contents.size() != before) {
                java.lang.reflect.Field field = tab.getClass().getDeclaredField("displayItems");
                field.setAccessible(true);
                field.set(tab, contents);
            }
        } catch (Throwable failure) {
            Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
            System.out.println("[Puzzle] creative tab contents event failed: " + cause);
        }
    }

    /**
     * Delivers the Forge {@code BuildCreativeModeTabContentsEvent} from the same patch point as the
     * NeoForge driver. Resolved reflectively so this core guard never imports Forge classes.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void fireForgeContents(Object tab, Object parameters, java.util.List contents) {
        ClassLoader loader = gameLoader;
        if (loader == null) {
            return;
        }
        try {
            Class<?> forgeDriver = Class.forName(
                    "net.minecraftforge.impl.ForgeCreativeTabDriver", true, loader);
            java.lang.reflect.Method forgeFire = null;
            for (java.lang.reflect.Method candidate : forgeDriver.getDeclaredMethods()) {
                if (candidate.getName().equals("fire") && candidate.getParameterCount() == 3) {
                    forgeFire = candidate;
                    break;
                }
            }
            if (forgeFire == null) {
                return;
            }
            forgeFire.setAccessible(true);
            forgeFire.invoke(null, tab, parameters, contents);
        } catch (Throwable failure) {
            Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
            System.out.println("[Puzzle] forge creative tab contents event failed: " + cause);
        }
    }

    /** True when the stack must be skipped: a block item whose block never got registered. */
    public static boolean skip(Object stack) {
        if (stack == null) {
            return true;
        }
        try {
            Object count = stack.getClass().getMethod("getCount").invoke(stack);
            if (count instanceof Integer size && size != 1) {
                return true;
            }
            Object item = stack.getClass().getMethod("getItem").invoke(stack);
            if (item == null) {
                return true;
            }
            Class<?> type = item.getClass();
            boolean blockItem = false;
            while (type != null) {
                if ("net.minecraft.world.item.BlockItem".equals(type.getName())) {
                    blockItem = true;
                    break;
                }
                type = type.getSuperclass();
            }
            if (!blockItem) {
                return false;
            }
            Method getBlock = type.getMethod("getBlock");
            return getBlock.invoke(item) == null;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
