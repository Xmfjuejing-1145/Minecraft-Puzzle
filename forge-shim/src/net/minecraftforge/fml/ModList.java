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
package net.minecraftforge.fml;

import java.lang.annotation.ElementType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Minimal Forge ModList. Containers are registered when their mod class is instantiated. */
public final class ModList {

    private static final Map<String, ModContainer> MODS = new LinkedHashMap<>();
    private static final Map<String, Metadata> METADATA = new LinkedHashMap<>();

    private ModList() {
    }

    public static ModList get() {
        return new ModList();
    }

    /**
     * Records plain metadata parsed from the mod descriptor ahead of container creation. The
     * container is created lazily when a mod class is instantiated or a subscriber registered, so
     * the metadata is held here and applied by {@link #register(String)}.
     */
    public static void primeMetadata(String modId, String displayName, String versionString,
                                     String description) {
        if (modId == null || modId.isEmpty()) {
            return;
        }
        METADATA.put(modId, new Metadata(displayName, versionString, description));
    }

    public static ModContainer register(String modId) {
        ModContainer container = MODS.computeIfAbsent(modId, id -> new ModContainer(id, null));
        Metadata metadata = METADATA.get(modId);
        if (metadata != null) {
            container.setDisplayName(metadata.displayName());
            container.setVersionString(metadata.versionString());
            container.setDescription(metadata.description());
        }
        return container;
    }

    /**
     * Reflection-scans the loaded mod class and records its scan-data entries: the class itself
     * (with superclass / interfaces) and every {@code @SubscribeEvent} subscriber method
     * (annotation type, method target, member name and annotation values). This mirrors the
     * annotations/classes sets a real {@code ModFileScanData} carries after jar scanning; the
     * Puzzle runtime discovers entries through loaded reflection rather than raw jar bytecode
     * (no jar/bytecode scan pipeline is present in this runtime).
     */
    public static void scanModClass(String modId, Class<?> type) {
        if (modId == null || type == null) {
            return;
        }
        ModContainer container = MODS.get(modId);
        if (container == null) {
            return;
        }
        Set<String> interfaces = new LinkedHashSet<>();
        for (Class<?> itf : type.getInterfaces()) {
            interfaces.add(itf.getName());
        }
        String superName = type.getSuperclass() == null ? "" : type.getSuperclass().getName();
        container.recordScanClass(new ClassData(type.getName(), superName, interfaces));

        for (Class<?> current = type; current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                SubscribeEvent sub = method.getAnnotation(SubscribeEvent.class);
                if (sub == null || method.getParameterCount() != 1) {
                    continue;
                }
                Map<String, Object> annotationData = new LinkedHashMap<>();
                annotationData.put("priority", sub.priority().name());
                annotationData.put("receiveCanceled", sub.receiveCanceled());
                container.recordScanAnnotation(new AnnotationData(
                        SubscribeEvent.class.getName(), ElementType.METHOD, type.getName(),
                        method.getName(), annotationData));
            }
        }
    }

    /** Plain metadata snapshot recorded by {@link #primeMetadata(String, String, String, String)}. */
    private record Metadata(String displayName, String versionString, String description) {
    }

    public Optional<ModContainer> getModContainerById(String modId) {
        return Optional.ofNullable(MODS.get(modId));
    }

    /** First loaded mod whose constructed instance is an instance of {@code clazz}. */
    public <T> Optional<T> getModObjectById(String modId) {
        ModContainer container = MODS.get(modId);
        return container == null ? Optional.empty() : Optional.ofNullable(container.getMod()).map(o -> (T) o);
    }

    public Optional<ModContainer> getModContainerByObject(Object modObject) {
        if (modObject == null) {
            return Optional.empty();
        }
        for (ModContainer container : MODS.values()) {
            if (container.getMod() == modObject) {
                return Optional.of(container);
            }
        }
        return Optional.empty();
    }

    public List<ModContainer> getMods() {
        return new ArrayList<>(MODS.values());
    }

    public void forEachModContainer(BiConsumer<String, ModContainer> consumer) {
        for (Map.Entry<String, ModContainer> entry : MODS.entrySet()) {
            consumer.accept(entry.getKey(), entry.getValue());
        }
    }

    public void forEachModInOrder(Consumer<ModContainer> consumer) {
        for (ModContainer container : MODS.values()) {
            consumer.accept(container);
        }
    }

    public <T> Stream<T> applyForEachModContainer(Function<ModContainer, T> function) {
        List<T> results = new ArrayList<>();
        for (ModContainer container : MODS.values()) {
            results.add(function.apply(container));
        }
        return results.stream();
    }

    /**
     * Registered mod files as lightweight file-info snapshots. Real Forge 52.1.21 returns
     * {@code List<IModFileInfo>}; the forgespi interface and its Maven version types are not on the
     * shim class path, so the elements are snapshot records exposing the same accessor names as
     * the reference SPI ({@code getMods()} / {@code moduleName()} / {@code versionString()} /
     * {@code getLicense()} / {@code getFileProperties()}). Shape verified with {@code javap}
     * against {@code fmlcore-1.21.1-52.1.21.jar} and {@code forgespi.jar}.
     */
    public List<Object> getModFiles() {
        List<Object> files = new ArrayList<>();
        for (ModContainer container : MODS.values()) {
            files.add(toFileInfo(container));
        }
        return files;
    }

    /**
     * File-info snapshot owning the given mod id, or {@code null} when the mod is not loaded.
     * Real Forge returns the nullable {@code IModFileInfo} for the id.
     */
    public Object getModFileById(String modId) {
        if (modId == null || modId.isEmpty()) {
            return null;
        }
        for (ModContainer container : MODS.values()) {
            if (modId.equals(container.getModId())) {
                return toFileInfo(container);
            }
        }
        return null;
    }

    /**
     * Scan-data snapshots for the loaded mod files. Real Forge returns
     * {@code List<ModFileScanData>} carrying the per-file annotation/class scan results; this shim
     * does not scan jar bytecode at runtime, so the annotation/class sets are empty and the
     * snapshot lists the associated mod file info (the real scan-data model fields are preserved
     * as accessors).
     */
    public List<Object> getAllScanData() {
        List<ModFileInfoSnapshot> files = new ArrayList<>();
        Set<AnnotationData> annotations = new LinkedHashSet<>();
        Set<ClassData> classes = new LinkedHashSet<>();
        for (ModContainer container : MODS.values()) {
            files.add(toFileInfo(container));
            annotations.addAll(container.getScanAnnotations());
            classes.addAll(container.getScanClasses());
        }
        return List.of(new ModFileScanDataSnapshot(annotations, classes, files));
    }

    /** Iterates every registered mod file through the given consumer (real Forge iterates IModFiles). */
    public void forEachModFile(Consumer<Object> consumer) {
        for (Object file : getModFiles()) {
            consumer.accept(file);
        }
    }

    /** Maps every registered mod file with the given function (real Forge maps IModFiles). */
    public <T> Stream<T> applyForEachModFile(Function<Object, T> function) {
        return getModFiles().stream().map(function);
    }

    private ModFileInfoSnapshot toFileInfo(ModContainer container) {
        return new ModFileInfoSnapshot(container.getNamespace(), container.getVersionString(), "",
                Map.of(), List.of(container.getModInfo()));
    }

    /**
     * Lightweight snapshot of a real Forge {@code IModFileInfo}. The forgespi interface and its
     * {@code IConfigurable} / language-loader / {@code IModFile} types are not on this shim
     * class path, so the record exposes the same accessor names as the reference SPI; the blocked
     * handles ({@link #getFile()}, {@link #getConfig()}) return {@code null}.
     */
    public record ModFileInfoSnapshot(String moduleName, String versionString, String license,
            Map<String, Object> fileProperties, List<ModContainer.ModInfo> mods) {

        public List<ModContainer.ModInfo> getMods() {
            return mods;
        }

        public String moduleName() {
            return moduleName;
        }

        public String versionString() {
            return versionString;
        }

        public String getLicense() {
            return license;
        }

        public Map<String, Object> getFileProperties() {
            return fileProperties;
        }

        /** Reference SPI: required language loaders; not modelled in this runtime. */
        public List<Object> requiredLanguageLoaders() {
            return List.of();
        }

        /** Reference SPI: whether this mod file shows as a resource pack. */
        public boolean showAsResourcePack() {
            return false;
        }

        /** Reference SPI: whether this mod file shows as a data pack. */
        public boolean showAsDataPack() {
            return false;
        }

        /** Reference SPI: whether this mod file is client-side only. */
        public boolean isClientSideOnly() {
            return false;
        }

        /** Reference SPI: services used by this mod file. */
        public List<String> usesServices() {
            return List.of();
        }

        /** Reference SPI: owning {@code IModFile} handle; blocked type, {@code null} here. */
        public Object getFile() {
            return null;
        }

        /** Reference SPI: {@code IConfigurable} handle; blocked type, {@code null} here. */
        public Object getConfig() {
            return null;
        }
    }

    /**
     * Lightweight snapshot of a real Forge {@code ModFileScanData}. Entries are populated from
     * loaded-class reflection (see {@link #scanModClass(String, Class)}); raw jar-bytecode
     * scanning is not present in this runtime.
     */
    public record ModFileScanDataSnapshot(Set<AnnotationData> annotations, Set<ClassData> classes,
            List<ModFileInfoSnapshot> modFiles) {

        public Set<AnnotationData> getAnnotations() {
            return annotations;
        }

        public Set<ClassData> getClasses() {
            return classes;
        }

        public List<ModFileInfoSnapshot> getIModInfoData() {
            return modFiles;
        }

        /** Reference SPI: language-loader targets. */
        public Map<String, Object> getTargets() {
            return Map.of();
        }
    }

    /** One discovered annotation (reference: {@code ModFileScanData.AnnotationData}). */
    public record AnnotationData(String annotationType, ElementType targetType, String className,
            String memberName, Map<String, Object> annotationData) {

        public String annotationType() {
            return annotationType;
        }

        public ElementType targetType() {
            return targetType;
        }

        public String clazz() {
            return className;
        }

        public String memberName() {
            return memberName;
        }

        public Map<String, Object> annotationData() {
            return annotationData;
        }
    }

    /** One discovered class (reference: {@code ModFileScanData.ClassData}). */
    public record ClassData(String className, String superclassName, Set<String> interfaces) {

        public String clazz() {
            return className;
        }

        public String parent() {
            return superclassName;
        }

        public Set<String> interfaces() {
            return interfaces;
        }
    }

    public boolean isLoaded(String modId) {
        return MODS.containsKey(modId) || "forge".equals(modId) || "minecraft".equals(modId);
    }

    public int size() {
        return MODS.size();
    }
}
