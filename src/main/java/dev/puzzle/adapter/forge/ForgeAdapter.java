/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.adapter.forge;

import dev.puzzle.adapter.AdapterContext;
import dev.puzzle.adapter.ModAdapter;
import dev.puzzle.adapter.ModDescriptor;
import dev.puzzle.adapter.Platform;
import dev.puzzle.adapter.UnsupportedPlatformException;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads MinecraftForge mods ({@code META-INF/mods.toml}, javafml).
 *
 * <p>Since Forge 50 (1.20.6) the runtime uses Mojang's official mappings, so 1.21.1 Forge mods are
 * compiled against the same namespace Puzzle runs and need no bytecode remapping - only metadata
 * translation, a {@code @Mod} class lookup and the {@code net.minecraftforge.*} shim.</p>
 */
public final class ForgeAdapter implements ModAdapter {

    public static final String METADATA = "META-INF/mods.toml";
    private static final String MOD_ANNOTATION = "Lnet/minecraftforge/fml/common/Mod;";
    private static final String SUBSCRIBER_ANNOTATION =
            "Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;";
    private static final String ONLY_IN_ANNOTATION = "Lnet/minecraftforge/api/distmarker/OnlyIn;";

    private static final Pattern BLOCK_HEADER =
            Pattern.compile("(?m)^[ \\t]*\\[\\[([^\\]]+)\\]\\][ \\t]*(?:#.*)?$");

    @Override
    public Platform platform() {
        return Platform.FORGE;
    }

    @Override
    public boolean matches(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.getEntry(METADATA) != null;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public ModDescriptor read(Path jar, AdapterContext context) throws Exception {
        String toml;
        String manifest;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            try (InputStream in = zip.getInputStream(zip.getEntry(METADATA))) {
                toml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            manifest = readManifest(zip);
        }
        String header = topLevel(toml);
        String loader = scalar(header, "modLoader");
        if (loader != null && !loader.equals("javafml") && !loader.equals("lowcodefml")) {
            throw new UnsupportedPlatformException("mods.toml modLoader=" + loader
                    + " is not javafml; Forge language providers are not supported");
        }
        boolean clientSideOnly = boolScalar(header, "clientSideOnly");
        String side = System.getProperty("puzzle.side", "server");
        String manifestVersion = manifestAttribute(manifest, "Implementation-Version");

        String modId = null;
        String version = null;
        String name = null;
        for (Block block : blocks(toml)) {
            if (!block.header().equals("mods")) {
                continue;
            }
            String candidate = scalar(block.body(), "modId");
            if (candidate == null) {
                continue;
            }
            modId = candidate;
            version = scalar(block.body(), "version");
            name = scalar(block.body(), "displayName");
            break;
        }
        if (modId == null) {
            throw new UnsupportedPlatformException("mods.toml has no [[mods]] modId");
        }
        if (version != null && version.contains("${file.jarVersion}")) {
            version = version.replace("${file.jarVersion}",
                    manifestVersion == null || manifestVersion.isBlank() ? "0.0NONE" : manifestVersion);
        }

        Map<String, String> depends = new LinkedHashMap<>();
        List<String> mixinConfigs = new ArrayList<>();
        for (Block block : blocks(toml)) {
            if (block.header().startsWith("dependencies.")) {
                String dep = scalar(block.body(), "modId");
                String range = scalar(block.body(), "versionRange");
                if (dep != null) {
                    depends.put(dep, range == null ? "" : range);
                }
            } else if (block.header().equals("mixins")) {
                String config = scalar(block.body(), "config");
                if (config != null && !mixinConfigs.contains(config)) {
                    mixinConfigs.add(config);
                }
            }
        }
        // Older ForgeGradle jars (e.g. Mouse Tweaks) declare mixin configs in the manifest
        // ("MixinConfigs: a.mixins.json,b.mixins.json") instead of a [[mixins]] toml table.
        for (String config : manifestAttributes(manifest, "MixinConfigs")) {
            if (!mixinConfigs.contains(config)) {
                mixinConfigs.add(config);
            }
        }

        List<String> subscribers = new ArrayList<>();
        List<String> clientSubscribers = new ArrayList<>();
        String[] modClasses = findModClasses(jar, modId, subscribers, clientSubscribers);
        if (clientSideOnly && !"client".equals(side)) {
            System.out.println("[Puzzle] Forge mod " + modId + " is clientSideOnly -> skipped on " + side);
            return new ModDescriptor(modId, version == null ? "1.0.0" : version,
                    name == null ? modId : name, Platform.FORGE, jar,
                    Map.of(), depends, List.of(), List.of("clientSideOnly -> skipped on " + side));
        }
        if (modClasses[0] == null && modClasses[1] == null) {
            // Bundled jars (JarJar containers) carry their mods under META-INF/jarjar;
            // keep the container registered so nested jars are discovered, but without entrypoints.
            System.out.println("[Puzzle] Forge bundle " + modId + " (nested jars only)");
            return new ModDescriptor(modId, version == null ? "1.0.0" : version,
                    name == null ? modId : name, Platform.FORGE, jar,
                    Map.of(), depends, mixinConfigs, List.of());
        }
        Map<String, List<String>> entrypoints = new LinkedHashMap<>();
        if (clientSideOnly) {
            // A client-only Forge mod's constructor runs on the client and may already call
            // Minecraft.getInstance() (Mouse Tweaks does). Dispatch it with the client entrypoints
            // during Minecraft.<init> instead of at registry bootstrap; subscribers follow it there.
            String entryClass = modClasses[1] != null ? modClasses[1] : modClasses[0];
            entrypoints.put("client", List.of(entryClass));
            List<String> allSubscribers = new ArrayList<>(subscribers);
            allSubscribers.addAll(clientSubscribers);
            if (!allSubscribers.isEmpty()) {
                entrypoints.put("clientSubscriber", List.copyOf(allSubscribers));
            }
            System.out.println("[Puzzle] Forge mod " + modId + " -> client " + entryClass + " (clientSideOnly)");
        } else {
            if (modClasses[0] != null) {
                entrypoints.put("main", List.of(modClasses[0]));
            }
            if (modClasses[1] != null) {
                entrypoints.put("client", List.of(modClasses[1]));
            }
            if (!subscribers.isEmpty()) {
                entrypoints.put("subscriber", List.copyOf(subscribers));
            }
            if (!clientSubscribers.isEmpty()) {
                entrypoints.put("subscriberClient", List.copyOf(clientSubscribers));
            }
            System.out.println("[Puzzle] Forge mod " + modId + " -> " + modClasses[0]
                    + (modClasses[1] != null ? " (client " + modClasses[1] + ")" : ""));
        }
        return new ModDescriptor(modId, version == null ? "1.0.0" : version,
                name == null ? modId : name, Platform.FORGE, jar,
                entrypoints, depends, mixinConfigs, List.of());
    }

    private static String readManifest(ZipFile zip) throws Exception {
        ZipEntry entry = zip.getEntry("META-INF/MANIFEST.MF");
        if (entry == null) {
            return "";
        }
        try (InputStream in = zip.getInputStream(entry)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Value of a manifest main attribute (continuation lines unfolded), or null. */
    private static String manifestAttribute(String manifest, String name) {
        List<String> values = manifestAttributes(manifest, name);
        return values.isEmpty() ? null : values.get(0);
    }

    /**
     * All comma separated values of a manifest main attribute. Manifest lines longer than 72 bytes
     * are folded with a leading space on the next line, so unfold before matching.
     */
    private static List<String> manifestAttributes(String manifest, String name) {
        List<String> values = new ArrayList<>();
        if (manifest == null || manifest.isEmpty()) {
            return values;
        }
        String unfolded = manifest.replace("\r\n", "\n").replace('\r', '\n').replace("\n ", "");
        for (String line : unfolded.split("\n")) {
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            if (!line.substring(0, colon).trim().equalsIgnoreCase(name)) {
                continue;
            }
            for (String part : line.substring(colon + 1).split(",")) {
                String value = part.trim();
                if (!value.isEmpty() && !values.contains(value)) {
                    values.add(value);
                }
            }
        }
        return values;
    }

    /** The TOML text before the first {@code [[block]]} header (top-level scalars only). */
    private static String topLevel(String toml) {
        Matcher matcher = BLOCK_HEADER.matcher(toml);
        return matcher.find() ? toml.substring(0, matcher.start()) : toml;
    }

    private record Block(String header, String body) {
    }

    /** Splits a TOML document into {@code [[header]]} blocks with their bodies (comments kept). */
    private static List<Block> blocks(String toml) {
        List<Block> result = new ArrayList<>();
        Matcher matcher = BLOCK_HEADER.matcher(toml);
        int previousEnd = -1;
        String previousHeader = null;
        while (matcher.find()) {
            if (previousHeader != null) {
                result.add(new Block(previousHeader, toml.substring(previousEnd, matcher.start())));
            }
            previousHeader = matcher.group(1).trim();
            previousEnd = matcher.end();
        }
        if (previousHeader != null) {
            result.add(new Block(previousHeader, toml.substring(previousEnd)));
        }
        return result;
    }

    private static String scalar(String toml, String key) {
        Matcher matcher = Pattern
                .compile("(?m)^\\s*" + Pattern.quote(key) + "\\s*=\\s*\"([^\"]*)\"")
                .matcher(toml);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Reads an unquoted (or quoted) TOML boolean such as {@code clientSideOnly=true}. */
    private static boolean boolScalar(String toml, String key) {
        Matcher matcher = Pattern
                .compile("(?m)^\\s*" + Pattern.quote(key) + "\\s*=\\s*\"?(true|false)\"?\\s*(?:#.*)?$",
                        Pattern.CASE_INSENSITIVE)
                .matcher(toml);
        return matcher.find() && "true".equalsIgnoreCase(matcher.group(1));
    }

    /** Returns {@code [mainClass, clientClass]} (clientClass may be null). */
    private static String[] findModClasses(Path jar, String modId,
            List<String> subscribers, List<String> clientSubscribers) throws Exception {
        String main = null;
        String client = null;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String entryName = entry.getName();
                if (!entryName.endsWith(".class") || entryName.contains("META-INF/")) {
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    String[] found = annotationValues(new ClassReader(in.readAllBytes()));
                    String className = entryName.substring(0, entryName.length() - 6).replace('/', '.');
                    if (found[2] != null) {
                        String declaredMod = found[3];
                        if (declaredMod == null || declaredMod.isEmpty() || declaredMod.equals(modId)) {
                            if ("client".equals(found[1])) {
                                clientSubscribers.add(className);
                            } else {
                                subscribers.add(className);
                            }
                        }
                    }
                    if (modId.equals(found[0])) {
                        if ("client".equals(found[1])) {
                            if (client == null) {
                                client = className;
                            }
                        } else if (main == null) {
                            main = className;
                        }
                    }
                } catch (Throwable ignored) {
                    // skip unreadable class
                }
            }
        }
        return new String[] {main, client};
    }

    /**
     * Returns {@code [modId, "client"|null, subscriberMarker, subscriberModId]}:
     * index 1 marks a client-only class ({@code @OnlyIn(Dist.CLIENT)} or a client-only
     * {@code @Mod.EventBusSubscriber}), index 2 is set for {@code @Mod.EventBusSubscriber} classes
     * and index 3 carries that annotation's {@code modid} attribute.
     */
    private static String[] annotationValues(ClassReader reader) {
        String[] value = {null, null, null, null};
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (MOD_ANNOTATION.equals(descriptor)) {
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public void visit(String name, Object v) {
                            if ("value".equals(name) && v instanceof String s) {
                                value[0] = s;
                            }
                        }
                    };
                }
                if (SUBSCRIBER_ANNOTATION.equals(descriptor)) {
                    value[2] = "subscriber";
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        private boolean hasAny;
                        private boolean onlyClient = true;

                        @Override
                        public void visit(String name, Object v) {
                            if ("modid".equals(name) && v instanceof String s) {
                                value[3] = s;
                            }
                        }

                        @Override
                        public AnnotationVisitor visitArray(String name) {
                            if (!"value".equals(name)) {
                                return null;
                            }
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitEnum(String n, String desc, String val) {
                                    hasAny = true;
                                    if (!"CLIENT".equals(val)) {
                                        onlyClient = false;
                                    }
                                }

                                @Override
                                public void visitEnd() {
                                    if (hasAny && onlyClient) {
                                        value[1] = "client";
                                    }
                                }
                            };
                        }
                    };
                }
                if (ONLY_IN_ANNOTATION.equals(descriptor)) {
                    return new AnnotationVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitEnum(String name, String desc, String val) {
                            if ("value".equals(name) && "CLIENT".equals(val)) {
                                value[1] = "client";
                            }
                        }
                    };
                }
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return value;
    }
}