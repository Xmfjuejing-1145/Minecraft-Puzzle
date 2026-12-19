/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.boot;

import dev.puzzle.compat.CompatPatches;
import dev.puzzle.kernel.TransformPipeline;
import dev.puzzle.kernel.transform.AbstractDefaultMethodCompat;
import dev.puzzle.kernel.transform.AccessWidenerTransformer;
import dev.puzzle.kernel.transform.MixinTransformer;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Child-first for the classes that belong to the game or to mods, parent-first for everything else (the loader API, Mixin, ASM, log4j, netty, ...). */
public final class GameClassLoader extends URLClassLoader {
    private static final ThreadLocal<Boolean> COMPAT_READING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final Set<String> localClasses;
    private final Set<String> loadedClasses = ConcurrentHashMap.newKeySet();
    private final java.util.Map<String, byte[]> compatOutput = new java.util.concurrent.ConcurrentHashMap<>();
    private final TransformPipeline compatTransformer;
    private final TransformPipeline postGenerate;
    private volatile IMixinTransformer transformer;
    private volatile Boolean architecturyInMods;

    public GameClassLoader(URL[] urls, ClassLoader parent, Set<String> localClasses) {
        super("puzzle-game", urls, parent);
        this.localClasses = localClasses;
        AbstractDefaultMethodCompat.classBytes = this::rawClassBytes;
        // Stage metadata is declared by the transformers themselves; the pipeline sorts by
        // (stage, priority, registration order), which reproduces the legacy list order exactly
        // (compat patches are PATCH, AW is ACCESS, Mixin is MIXIN, structural fixups are POST).
        dev.puzzle.kernel.TransformSide side = dev.puzzle.kernel.TransformSide.current();
        String platform = System.getProperty("puzzle.platform", "unknown");
        this.compatTransformer = new TransformPipeline("compat", CompatPatches.stages(this), this, side, platform);
        java.util.List<dev.puzzle.kernel.ClassTransformer> postStages = new java.util.ArrayList<>(java.util.List.of(
                new AccessWidenerTransformer(),
                new MixinTransformer(this::getTransformer, this),
                new dev.puzzle.compat.BlockPostStage(),
                new dev.puzzle.compat.BlockEntityTypePostStage(),
                new dev.puzzle.compat.DimensionDataStoragePostStage(),
                // Run the interface graft once more after Mixin: some mixins copy their members into the target but never add the interface they declare (observed with FerriteCore's FastMapStateHolderMixin on…
                new dev.puzzle.kernel.transform.MixinInterfaceStage(this),
                new dev.puzzle.kernel.transform.MutableFieldStage(),
                new AbstractDefaultMethodCompat()));
        if (dev.puzzle.platform.forge.family.FamilyRuntime.accessTransformersEnabled()) {
            // P4 phase B opt-in (default off): forge-family AT rules run in ACCESS right after the access widener.
            postStages.add(dev.puzzle.platform.forge.family.FamilyRuntime.accessTransformer());
            System.out.println("[Puzzle] platform-forge-family ACCESS transformer enabled (-D"
                    + dev.puzzle.platform.forge.family.FamilyRuntime.ACCESS_PROPERTY + "=true)");
        }
        this.postGenerate = new TransformPipeline("post", postStages, this, side, platform);
        if (dev.puzzle.kernel.Diag.enabled("transform")) {
            reportPipelineConflicts(compatTransformer);
            reportPipelineConflicts(postGenerate);
        }
    }

    private static void reportPipelineConflicts(TransformPipeline pipeline) {
        System.out.println("[Puzzle] pipeline " + pipeline.id() + " snapshot=" + pipeline.snapshot()
                + " entries=" + pipeline.entries().size() + " conflicts=" + pipeline.conflicts().size());
        for (TransformPipeline.Conflict conflict : pipeline.conflicts()) {
            System.out.println("[Puzzle]   conflict " + conflict.stage() + " p=" + conflict.priority()
                    + " " + conflict.reason() + " " + conflict.transformers());
        }
    }

    /** Emits the transform attribution report(s) for a class that failed verification/linkage. */
    private void reportTransformFailure(String name, byte[] bytes, Throwable failure) {
        try {
            System.out.println(compatTransformer.report(name, failure));
            System.out.println(postGenerate.report(name, failure));
            compatTransformer.dumpFailed(name, bytes);
            System.out.println("[Puzzle] final bytes for " + name + ": "
                    + (bytes == null ? 0 : bytes.length) + " bytes (sha256="
                    + (bytes == null ? "-" : dev.puzzle.kernel.TransformPipeline.sha256(bytes)) + ")");
        } catch (Throwable ignored) {
            // diagnostics must never mask the original linkage error
        }
    }

    /** Fabric API shims live in Puzzle's own jar but reference Minecraft types, so they must be defined by this loader (which can see the game jar). */
    private static boolean localFirst(String name) {
        return name.startsWith("net.fabricmc.fabric.") || name.startsWith("net.neoforged.")
                || name.startsWith("net.minecraftforge.")
                || name.startsWith("dev.architectury.placeholder.")
                || name.startsWith("dev.puzzle.bridge.");
    }

    private byte[] readArchitecturyJar(String className) {
        String entryName = className.replace('.', '/') + ".class";
        for (java.net.URL url : getURLs()) {
            try {
                String path = url.getPath();
                if (!path.contains("architectury")) {
                    continue;
                }
                String filePart = archivePath(url);
                if (filePart == null) {
                    continue;
                }
                if (filePart.startsWith("file:")) {
                    filePart = filePart.substring("file:".length());
                }
                java.io.File file = new java.io.File(filePart);
                if (!file.isFile()) {
                    continue;
                }
                try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
                    java.util.zip.ZipEntry entry = zip.getEntry(entryName);
                    if (entry != null) {
                        try (java.io.InputStream in = zip.getInputStream(entry)) {
                            return in.readAllBytes();
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** Resolves a URL on the game classpath to the archive file it reads from, supporting both {@code jar:file:/x.jar!/} and plain {@code file:/x.jar} URLs (the latter is how mod jars are added by {@link… */
    private static String archivePath(java.net.URL url) {
        String path = url.getPath();
        if ("jar".equals(url.getProtocol())) {
            int bang = path.indexOf("!/");
            if (bang < 0) {
                return null;
            }
            return java.net.URLDecoder.decode(path.substring(0, bang), java.nio.charset.StandardCharsets.UTF_8);
        }
        if ("file".equals(url.getProtocol())) {
            return java.net.URLDecoder.decode(path, java.nio.charset.StandardCharsets.UTF_8);
        }
        return null;
    }

    private boolean architecturyInMods() {
        Boolean cached = architecturyInMods;
        if (cached != null) {
            return cached;
        }
        if (localClasses.contains("dev.architectury.platform.Platform")) {
            architecturyInMods = Boolean.TRUE;
            return true;
        }
        boolean found = false;
        for (java.net.URL url : getURLs()) {
            try {
                String filePart = archivePath(url);
                if (filePart == null || !dev.puzzle.adapter.ModFiles.isModArchiveName(filePart)) {
                    continue;
                }
                if (filePart.startsWith("file:")) {
                    filePart = filePart.substring("file:".length());
                }
                java.io.File file = new java.io.File(filePart);
                if (!file.isFile()) {
                    continue;
                }
                try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
                    if (zip.getEntry("dev/architectury/platform/Platform.class") != null) {
                        found = true;
                        break;
                    }
                }
            } catch (Throwable ignored) {
                // ignore unreadable classpath entries
            }
        }
        architecturyInMods = found;
        return found;
    }

    /** Bytes Mixin should read for {@code name}. */
    private static byte[] widenPackagePrivate(String name, byte[] bytes) {
        try {
            org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
            new org.objectweb.asm.ClassReader(bytes).accept(node, 0);
            int access = node.access;
            if ((access & (org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_PRIVATE)) != 0
                    || (access & org.objectweb.asm.Opcodes.ACC_SYNTHETIC) == 0
                    && !node.name.contains("$")) {
                return bytes;
            }
            node.access = access | org.objectweb.asm.Opcodes.ACC_PUBLIC;
            // Anonymous classes get package-private constructors, but Mixin inlines their use into the (other-package) target class, so the constructor and members must be public too.
            for (org.objectweb.asm.tree.MethodNode method : node.methods) {
                method.access = (method.access
                        & ~(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_PROTECTED))
                        | org.objectweb.asm.Opcodes.ACC_PUBLIC;
            }
            for (org.objectweb.asm.tree.FieldNode field : node.fields) {
                field.access = (field.access
                        & ~(org.objectweb.asm.Opcodes.ACC_PRIVATE | org.objectweb.asm.Opcodes.ACC_PROTECTED));
            }
            org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
            node.accept(writer);
            if (Boolean.getBoolean("puzzle.debug.mixin")) {
                System.out.println("[Puzzle] widened mixin helper " + name);
            }
            return writer.toByteArray();
        } catch (Throwable ignored) {
            return bytes;
        }
    }

    public byte[] mixinClassBytes(String name) {
        byte[] raw = rawClassBytes(name);
        if (raw == null) {
            return null;
        }
        if (corpusSearch(raw, "Lorg/spongepowered/asm/mixin/Mixin;")) {
            return raw;
        }
        byte[] patched = compatOutput.get(name);
        if (patched == null) {
            patched = compatOutput.get(name.replace('/', '.'));
        }
        if (patched == null) {
            patched = compatOutput.get(name.replace('.', '/'));
        }
        if (patched == null && name.startsWith("net/minecraft") && !COMPAT_READING.get()) {
            // Mixin may inspect a target class before that class is loaded; apply compat on demand so grafted members (e.g. NeoForge Entity API) are visible to it.
            COMPAT_READING.set(true);
            try {
                patched = dev.puzzle.compat.CompatPatches.apply(name, raw, this);
                compatOutput.put(name, patched);
            } catch (Throwable ignored) {
                patched = null;
            } finally {
                COMPAT_READING.set(false);
            }
        }
        if (name.contains("registries/DeferredRegister") && System.getProperty("puzzle.debug.dumpdr") != null) {
            try {
                java.nio.file.Files.write(java.nio.file.Path.of("/tmp/dr_raw.class"), raw);
                java.nio.file.Files.write(java.nio.file.Path.of("/tmp/dr_patched.class"), patched == null ? raw : patched);
            } catch (Throwable ignored) { }
        }
        return patched != null ? patched : raw;
    }

    private static boolean corpusSearch(byte[] bytes, String text) {
        byte[] needle = text.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        outer:
        for (int i = 0; i <= bytes.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (bytes[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    public void setTransformer(IMixinTransformer transformer) {
        this.transformer = transformer;
    }

    private IMixinTransformer getTransformer() {
        IMixinTransformer live = dev.puzzle.mixin.MixinEngine.currentTransformer();
        return live != null ? live : transformer;
    }

    public boolean isLoaded(String name) {
        return loadedClasses.contains(name);
    }

    /** Adds a jar/directory at runtime (FabricLauncher.addToClassPath) and indexes its classes. */
    public void addPath(java.nio.file.Path path) {
        try {
            addURL(path.toUri().toURL());
            if (java.nio.file.Files.isRegularFile(path)) {
                try (var zip = new java.util.zip.ZipFile(path.toFile())) {
                    var entries = zip.entries();
                    while (entries.hasMoreElements()) {
                        String entry = entries.nextElement().getName();
                        if (entry.endsWith(".class")) {
                            localClasses.add(entry.substring(0, entry.length() - 6).replace('/', '.'));
                        }
                    }
                }
            }
            if (dev.puzzle.kernel.Diag.enabled("classpath")) {
                System.out.println("[Puzzle] added runtime classpath entry " + path.getFileName());
            }
        } catch (Throwable failure) {
            System.out.println("[Puzzle] could not add classpath entry " + path + ": " + failure);
        }
    }

    private boolean customSkinLoaderScanned;

    private void scanCustomSkinLoader() {
        if (customSkinLoaderScanned) {
            return;
        }
        customSkinLoaderScanned = true;
        String gameDir = System.getProperty("puzzle.gameDir");
        if (gameDir == null) {
            return;
        }
        java.nio.file.Path core = java.nio.file.Path.of(gameDir, "CustomSkinLoader", "Core");
        if (!java.nio.file.Files.isDirectory(core)) {
            return;
        }
        try (var stream = java.nio.file.Files.list(core)) {
            stream.filter(p -> p.toString().endsWith(".jar")).forEach(this::addPath);
        } catch (Throwable ignored) {
        }
    }

    private static void reportJdkMismatch(String name, UnsupportedClassVersionError error) {
        String message = error.getMessage() == null ? "" : error.getMessage();
        int required = 0;
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("class file version (\\d+)").matcher(message);
        if (matcher.find()) {
            required = Integer.parseInt(matcher.group(1)) - 44;
        }
        int current = Runtime.version().feature();
        System.out.println("[Puzzle] ============================================================");
        System.out.println("[Puzzle] JDK VERSION MISMATCH");
        System.out.println("[Puzzle]   class: " + name.replace('/', '.'));
        System.out.println("[Puzzle]   needs Java " + (required > 0 ? required : "?")
                + "+, current runtime is Java " + current);
        System.out.println("[Puzzle]   fix: install a newer JDK and set PUZZLE_JAVA_HOME=/path/to/jdk");
        System.out.println("[Puzzle]        (or export JAVA_HOME before launching; the launcher"
                + " prefers JDK 21 by default)");
        System.out.println("[Puzzle] ============================================================");
    }

    public byte[] rawClassBytes(String className) {
        if (className.startsWith("dev.architectury.")) {
            byte[] preferred = readArchitecturyJar(className);
            if (preferred != null) {
                return preferred;
            }
        }
        String resource = className.replace('.', '/') + ".class";
        URL url = findResource(resource);
        if (url == null && getParent() != null) {
            url = getParent().getResource(resource);
        }
        if (url == null && className.replace('/', '.').startsWith("customskinloader.")) {
            scanCustomSkinLoader();
            url = findResource(className.replace('.', '/') + ".class");
        }
        if (url == null) {
            return null;
        }
        try (InputStream in = url.openStream()) {
            return in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    public InputStream rawResource(String name) {
        URL url = findResource(name);
        if (url == null) {
            return null;
        }
        try {
            return url.openStream();
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> type = findLoadedClass(name);
            if (type == null) {
                if (name.startsWith("dev.architectury.") && architecturyInMods()) {
                    // The real Architectury jar is on the game classpath. Loading Platform from the mod jar but Platform$Handle from Puzzle's shim splits the type across loaders (REI: "loader constraint violation ...
                    type = findClass(name);
                } else if (localFirst(name)) {
                    try {
                        type = findClass(name);
                    } catch (ClassNotFoundException ignored) {
                        type = getParent().loadClass(name);
                    }
                } else if (localClasses.contains(name)) {
                    type = findClass(name);
                } else {
                    try {
                        type = getParent().loadClass(name);
                    } catch (ClassNotFoundException ignored) {
                        type = findClass(name);
                    }
                }
            }
            if (resolve) {
                resolveClass(type);
            }
            return type;
        }
    }

    /** Cross-version translation can reference a Minecraft class that no longer exists in the target version (for example 1.20.1 {@code AdvancementList}). */
    private static byte[] stubRemovedClass(String name) {
        try {
            org.objectweb.asm.ClassWriter writer = new org.objectweb.asm.ClassWriter(0);
            writer.visit(org.objectweb.asm.Opcodes.V17, org.objectweb.asm.Opcodes.ACC_PUBLIC,
                    name.replace('.', '/'), null, "java/lang/Object", null);
            org.objectweb.asm.MethodVisitor ctor = writer.visitMethod(
                    org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
            ctor.visitCode();
            ctor.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
            ctor.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, "java/lang/Object",
                    "<init>", "()V", false);
            ctor.visitInsn(org.objectweb.asm.Opcodes.RETURN);
            ctor.visitMaxs(1, 1);
            ctor.visitEnd();
            writer.visitEnd();
            return writer.toByteArray();
        } catch (Throwable failure) {
            return null;
        }
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
        if (Boolean.getBoolean("puzzle.debug.classsource") && name.startsWith(System.getProperty("puzzle.debug.classsource.match", "io.wispforest.accessories"))) {
            String path = name.replace('.', '/') + ".class";
            System.out.println("[Puzzle] class source " + name + " -> " + findResource(path));
        }
        byte[] bytes = rawClassBytes(name);
        if (bytes != null) {
            int beforeCompat = bytes.length;
            bytes = compatTransformer.apply(name, bytes);
            if (bytes != null) {
                compatOutput.put(name, bytes);
                compatOutput.put(name.replace('.', '/'), bytes);
                String dumpCompat = System.getProperty("puzzle.debug.dumpcompat");
                if (dumpCompat != null && name.contains(dumpCompat)) {
                    try {
                        java.nio.file.Path target = java.nio.file.Path.of("/tmp/compatdump",
                                name.replace('.', '/') + ".class");
                        java.nio.file.Files.createDirectories(target.getParent());
                        java.nio.file.Files.write(target, bytes);
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (name.startsWith("net.minecraft.client.renderer.ItemBlockRenderTypes")) {
                System.out.println("[Puzzle] classload-compat " + name + " " + beforeCompat + "->"
                        + (bytes == null ? "null" : bytes.length));
            }
        } else {
            // Mixin generates synthetic inner classes (e.g. Target$Anonymous$<hash>); ask it before falling back to Puzzle's own generated glue classes.
            IMixinTransformer mixin = transformer;
            if (mixin != null) {
                try {
                    bytes = mixin.generateClass(
                            org.spongepowered.asm.mixin.MixinEnvironment.getDefaultEnvironment(), name);
                } catch (Throwable ignored) {
                    bytes = null;
                }
            }
            if (bytes == null) {
                bytes = dev.puzzle.compat.GeneratedClasses.generate(name.replace('.', '/'));
            }
        }
        if (bytes == null && name.startsWith("net.minecraft.class_")
                && !"false".equalsIgnoreCase(System.getProperty("puzzle.plus", "true"))) {
            bytes = stubRemovedClass(name);
            if (bytes != null) {
                System.out.println("[Puzzle+] synthesized compat stub for removed class " + name);
            }
        }
        if (bytes == null) {
            throw new ClassNotFoundException(name);
        }
        int beforePost = bytes.length;
        bytes = postGenerate.apply(name, bytes);
        if (bytes != null && (name.startsWith("net.minecraft.client.renderer.ItemBlockRenderTypes")
                || name.startsWith("net.minecraft.world.item.ItemStack")
                || name.startsWith("net.minecraft.client.renderer.item.ItemProperties"))) {
            System.out.println("[Puzzle] classload " + name + " post=" + beforePost + "->"
                    + (bytes == null ? "null" : bytes.length));
        }
        // Mixin inlines references to its own package-private helper/anonymous classes into the (differently packaged) target class, which the JVM then rejects with IllegalAccessError.
        if (bytes != null && name.contains(".mixin.")) {
            bytes = widenPackagePrivate(name, bytes);
        }
        Class<?> type;
        try {
            type = defineClass(name, bytes, 0, bytes.length);
        } catch (UnsupportedClassVersionError tooNew) {
            reportJdkMismatch(name, tooNew);
            throw tooNew;
        } catch (VerifyError | ClassFormatError | IllegalAccessError | NoClassDefFoundError linkage) {
            // Attribution on failure: which transformer/stage produced the bytes that broke.
            reportTransformFailure(name, bytes, linkage);
            throw linkage;
        }
        loadedClasses.add(name);
        return type;
    }
}
