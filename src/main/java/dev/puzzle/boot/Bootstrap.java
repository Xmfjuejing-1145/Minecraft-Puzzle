/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.boot;

import dev.puzzle.adapter.ModDescriptor;
import dev.puzzle.api.GameStartingEvent;
import dev.puzzle.api.Puzzle;
import dev.puzzle.boot.plan.BootstrapContext;
import dev.puzzle.boot.plan.LaunchPlan;
import dev.puzzle.boot.plan.LaunchPlanner;
import dev.puzzle.mixin.MixinEngine;

import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stage 2: parses launch options, delegates discovery + classpath assembly to the planner, then
 * builds the game class loader, runs the adapter chain, initialises every recognised mod and hands
 * control to Minecraft.
 */
public final class Bootstrap {

    /** Silences every client launched by Puzzle (the user asked for no audio). */
    private static void muteClient(Path gameDir) {
        Path options = gameDir.resolve("options.txt");
        java.util.List<String> lines = new java.util.ArrayList<>();
        java.util.Set<String> written = new java.util.HashSet<>();
        try {
            if (java.nio.file.Files.isRegularFile(options)) {
                for (String line : java.nio.file.Files.readAllLines(options)) {
                    if (line.startsWith("soundCategory_")) {
                        String key = line.substring(0, line.indexOf(':'));
                        lines.add(key + ":0.0");
                        written.add(key);
                    } else {
                        lines.add(line);
                    }
                }
            }
            for (String category : new String[]{"master", "music", "record", "weather", "block",
                    "hostile", "neutral", "player", "ambient", "voice", "ui"}) {
                if (!written.contains("soundCategory_" + category)) {
                    lines.add("soundCategory_" + category + ":0.0");
                }
            }
            java.nio.file.Files.write(options, lines);
            System.out.println("[Puzzle] client audio disabled (options.txt)");
        } catch (Throwable failure) {
            System.out.println("[Puzzle] could not mute client: " + failure);
        }
    }

    private static void fireClientSetup(ClassLoader game) {
        try {
            Class<?> driver = Class.forName("net.neoforged.fml.event.lifecycle.LifecycleEventDriver", true, game);
            driver.getMethod("postClientSetup").invoke(null);
        } catch (Throwable failure) {
            System.out.println("[Puzzle] client setup event failed: " + failure);
        }
        try {
            Class<?> driver = Class.forName("net.minecraftforge.fml.event.lifecycle.ForgeLifecycleDriver", true, game);
            driver.getMethod("postClientSetup").invoke(null);
        } catch (Throwable failure) {
            System.out.println("[Puzzle] forge client setup event failed: " + failure);
        }
    }

    private static void preInitCompatibility(GameClassLoader classLoader) {
        try {
            // Load an otherwise unused game class so every mixin config added by mods is prepared
            // before any target becomes reachable.
            Class.forName("net.minecraft.world.entity.animal.allay.Allay", false, classLoader);
        } catch (Throwable ignored) {
        }
        try {
            Class.forName("net.minecraft.commands.synchronization.ArgumentTypeInfos", true, classLoader);
        } catch (Throwable ignored) {
        }
        try {
            Class<?> plugin = Class.forName("org.embeddedt.modernfix.core.ModernFixMixinPlugin", true,
                    classLoader);
            plugin.getField("instance").set(null, plugin.getDeclaredConstructor().newInstance());
        } catch (Throwable ignored) {
        }
    }

    /**
     * Publishes the mod id/path table to the NeoForge shim loaded by {@code loader}. The shim is
     * child-first in the game loader, so the app-loader copy does not see mods' lookups.
     */
    private static void publishModList(ClassLoader loader, LaunchPlan plan, String label) {
        try {
            java.util.List<String> ids = new java.util.ArrayList<>();
            java.util.Map<String, String> paths = new java.util.LinkedHashMap<>();
            for (dev.puzzle.adapter.ModDescriptor descriptor : plan.mods()) {
                if (descriptor.id() == null || descriptor.id().isEmpty()) {
                    continue;
                }
                if (!paths.containsKey(descriptor.id())) {
                    ids.add(descriptor.id());
                }
                if (descriptor.jar() != null) {
                    paths.putIfAbsent(descriptor.id(), descriptor.jar().toString());
                }
            }
            Class<?> fmlLoader = Class.forName("net.neoforged.fml.loading.FMLLoader", false, loader);
            fmlLoader.getMethod("setModIds", java.util.List.class).invoke(null, ids);
            fmlLoader.getMethod("setModPaths", java.util.Map.class).invoke(null, paths);
            if (Boolean.getBoolean("puzzle.debug.modlist")) {
                System.out.println("[Puzzle] mod list published to " + label + " loader: "
                        + ids.size() + " ids");
            }
        } catch (Throwable failure) {
            // shim not present or older layout; NeoForge mods then see an empty loading list
            System.out.println("[Puzzle] failed to publish NeoForge mod list to " + label + ": " + failure);
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("[Puzzle] ⚠ 未完成（WIP）开发版 0.1.0 — 功能不完整，请勿用于日常游戏 / incomplete build");
        long started = System.nanoTime();
        Map<String, String> options = new LinkedHashMap<>();
        List<String> gameArgs = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (arg.equals("--")) {
                for (int j = i + 1; j < args.length; j++) {
                    gameArgs.add(args[j]);
                }
                break;
            }
            if (arg.startsWith("--")) {
                options.put(arg.substring(2), i + 1 < args.length ? args[++i] : "");
            }
        }

        System.out.println("[Puzzle] game args: " + gameArgs);
        Path gameJar = Path.of(options.get("game-jar"));
        Path modsDir = Path.of(options.getOrDefault("mods", "mods"));
        Path gameDir = Path.of(System.getProperty("puzzle.gameDir",
                options.getOrDefault("game-dir", "."))).toAbsolutePath().normalize();
        String mainClass = options.getOrDefault("main-class", "net.minecraft.server.Main");
        String target = options.getOrDefault("target", "server");
        String mcVersion = options.getOrDefault("mc", "1.21.1");
        System.setProperty("puzzle.gameDir", gameDir.toString());
        System.setProperty("puzzle.side", target);
        System.setProperty("puzzle.mcVersion", mcVersion);
        System.setProperty("puzzle.mappingsTiny", gameDir.resolve(".puzzle").resolve("mappings")
                .resolve("fabric-" + mcVersion + "-intermediary-named.tiny").toString());

        BootstrapContext ctx = new BootstrapContext(gameJar, modsDir, gameDir, mainClass, target,
                mcVersion, gameArgs);
        LaunchPlan plan = LaunchPlanner.plan(ctx);
        java.util.List<dev.puzzle.api.ModInfo> earlyInfos = new java.util.ArrayList<>();
        for (dev.puzzle.adapter.ModDescriptor descriptor : plan.mods()) {
            earlyInfos.add(new dev.puzzle.api.ModInfo(descriptor.id(), descriptor.version(),
                    descriptor.name(), descriptor.platform().id(), descriptor.jar(),
                    descriptor.entrypoints(), descriptor.depends()));
        }
        dev.puzzle.shim.FabricLoaderShim.registerModJars(earlyInfos);
        // ModernFix's early config expects its own mixins to have been prepared; with the mixin
        // engine active its bootstrap throws. Default the engine off for packs that ship it unless
        // the user explicitly asked for mixins.
        if (System.getProperty("puzzle.mixins.apply") == null) {
            for (dev.puzzle.adapter.ModDescriptor descriptor : plan.mods()) {
                if ("modernfix".equals(descriptor.id())) {
                    System.setProperty("puzzle.mixins.apply", "false");
                    System.out.println("[Puzzle] modernfix present: mod mixins default to off");
                    break;
                }
            }
        }
        dev.puzzle.mixin.MixinEngine.warmUp();
        publishModList(Bootstrap.class.getClassLoader(), plan, "parent");

        GameClassLoader classLoader = new GameClassLoader(plan.urls().toArray(URL[]::new),
                Bootstrap.class.getClassLoader(), plan.localClasses());
        // The NeoForge shim (FMLLoader/LoadingModList) is child-first, so the game loader defines
        // its own copy: publish the mod list against that copy as well or getModFileById() is empty.
        publishModList(classLoader, plan, "game");

        try {
            java.util.Set<java.nio.file.Path> jars = new java.util.LinkedHashSet<>();
            plan.mods().stream()
                    .map(dev.puzzle.adapter.ModDescriptor::jar)
                    .filter(java.util.Objects::nonNull)
                    .forEach(jars::add);
            for (java.net.URL url : classLoader.getURLs()) {
                if (!"file".equals(url.getProtocol())) {
                    continue;
                }
                try {
                    java.nio.file.Path path = java.nio.file.Path.of(url.toURI());
                    if (dev.puzzle.adapter.ModFiles.isModArchive(path) && java.nio.file.Files.isRegularFile(path)) {
                        jars.add(path);
                    }
                } catch (java.net.URISyntaxException ignored) {
                }
            }
            dev.puzzle.compat.MixinAccessorRegistry.scan(java.util.List.copyOf(jars));
            dev.puzzle.compat.MixinInterfaceRegistry.scan(java.util.List.copyOf(jars));
        } catch (Throwable failure) {
            System.out.println("[Puzzle] mixin accessor scan failed: " + failure);
        }
        Thread.currentThread().setContextClassLoader(classLoader);
        try {
            java.nio.file.Files.createDirectories(plan.context().gameDir().resolve("config"));
        } catch (java.io.IOException ignored) {
            // best effort
        }

        java.nio.file.Path plusShim = java.nio.file.Path.of(System.getProperty("puzzle.home", "."))
                .resolve("plus-shim.jar");
        if (java.nio.file.Files.isRegularFile(plusShim)) {
            // The shim must be reachable whenever a translated jar is on the classpath. Cache hits do
            // not call translate() again, so translatedAny() is false on warm starts even though the
            // translated jars still reference dev.puzzle.plus.LegacyPackets.
            classLoader.addPath(plusShim);
            if (dev.puzzle.plus.PuzzlePlus.translatedAny()) {
                dev.puzzle.api.Puzzle.setDiscoveryLoader(new DiscoveryLoader(plan));
                System.out.println("[Puzzle+] cross-version API shims loaded");
            }
        }
        if (!plan.mixinConfigs().isEmpty()) {
            if (Boolean.getBoolean("puzzle.debug.mixin.configs")) {
                System.out.println("[Puzzle] plan mixin configs: " + plan.mixinConfigs().size()
                        + " shape=" + plan.mixinConfigs().stream()
                                .filter(c -> c.contains("shape")).toList());
            }
            MixinEngine.start(classLoader, gameJar.toUri(), target, plan.mixinConfigs());
            if (dev.puzzle.mixin.MixinSettings.enabled()) {
                // Select configs here, on the main thread, while the mod list is already published:
                // doing it lazily from the first transformed class can run during Netty/render
                // class loading and stall the client.
                MixinEngine.ensureSelected();
            }
        }

        try {
            Class<?> modList = Class.forName("net.neoforged.fml.ModList", true, classLoader);
            var register = modList.getMethod("registerScanJar", Path.class);
            for (ModDescriptor mod : plan.mods()) {
                register.invoke(null, mod.jar());
            }
            for (Path jar : plan.nested()) {
                register.invoke(null, jar);
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> packs = Class.forName("net.neoforged.neoforge.client.PuzzleModPacks", true, classLoader);
            java.util.List<java.nio.file.Path> jars = plan.mods().stream()
                    .map(dev.puzzle.adapter.ModDescriptor::jar)
                    .filter(java.util.Objects::nonNull)
                    .distinct()
                    .toList();
            packs.getMethod("setJars", java.util.List.class).invoke(null, jars);
            System.out.println("[Puzzle] mod jars for resource packs: " + jars.size());
        } catch (Throwable failure) {
            System.out.println("[Puzzle] mod resource pack setup failed: " + failure);
        }

        ModLoaderImpl loader = new ModLoaderImpl("0.1.0", gameDir, plan.mods(), classLoader, target);
        Puzzle.setLoader(loader);
        // Registry-safe window: run mod initialisers inside BuiltInRegistries.bootStrap (see mixin).
        // Materialise NeoForge extensible-enum constants before BuiltInRegistries.bootStrap registers
        // anything: vanilla's structure/biome registrations initialise MobSpawnSettings$SpawnerData and
        // Biome, whose codecs capture MobCategory.CODEC at class-init time. Refreshing after that point
        // leaves those codecs stale (Aether's extra MobCategory constants become "Unknown element name").
        ModBootstrap.scheduleEnumExtensions(() -> EnumExtensionLoader.apply(plan.mods(), classLoader, target));
        ModBootstrap.schedule(() -> {
            ModBootstrap.runEnumExtensionsIfPending();
            preInitCompatibility(classLoader);
            loader.initialize();
            loader.events().post(new GameStartingEvent(mainClass, target));
        });

        loader.log("prepared in " + ((System.nanoTime() - started) / 1_000_000) + " ms"
                + " (mod discovery + remap " + plan.discoveryMs() + " ms, "
                + plan.localClasses().size() + " classes indexed)");
        if ("client".equals(target)) {
            // Mod client entrypoints and FMLClientSetupEvent must run inside Minecraft.<init>, before
            // EntityRenderers.createEntityRenderers(): NeoForge mods register renderers there, and a
            // later dispatch leaves every modded renderer missing.
            dev.puzzle.compat.ClientInit.setHook(() -> {
                // Registry bootstrap can be skipped when a mixin fails inside Bootstrap.bootStrap;
                // make sure mod initialisers still run before any client entrypoint.
                dev.puzzle.boot.ModBootstrap.runIfPending();
                loader.initializeClient();
                fireClientSetup(classLoader);
            });
            loader.log("client entrypoints will run during Minecraft construction");
        }

        String referenceShot = System.getProperty("puzzle.referenceScreenshot");
        if (referenceShot != null && !referenceShot.isBlank() && "client".equals(target)) {
            dev.puzzle.compat.AutoConnectSupport.startReference(classLoader, referenceShot,
                    Integer.getInteger("puzzle.referenceTicks", 40));
        }
        String autoConnect = System.getProperty("puzzle.autoconnect");
        if (autoConnect != null && !autoConnect.isBlank() && "client".equals(target)) {
            dev.puzzle.compat.AutoConnectSupport.start(classLoader, autoConnect);
        }
        boolean devSilent = Boolean.getBoolean("puzzle.dev.silent")
                || "1".equals(System.getenv("PUZZLE_DEV"));
        if ("client".equals(target) && devSilent) {
            muteClient(gameDir);
        }
        loader.log("invoking " + mainClass);
        try {
            Class<?> main = Class.forName(mainClass, true, classLoader);
            main.getMethod("main", String[].class).invoke(null, (Object) gameArgs.toArray(String[]::new));
            if (!ModBootstrap.ran()) {
                loader.log("warning: game main returned without triggering mod initialisation");
            }
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            loader.log("game exited with " + cause);
            cause.printStackTrace(System.out);
            System.exit(1);
        }
    }
}
