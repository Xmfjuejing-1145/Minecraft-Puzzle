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

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.config.IConfigEvent;
import net.minecraftforge.fml.config.ModConfig;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Supplier;

/**
 * Minimal Forge mod container: mod id, its own event bus and the constructed mod instance.
 *
 * <p>Unlike real Forge, this shim deliberately does <em>not</em> implement
 * {@code net.minecraftforge.forgespi.language.IModInfo}: that interface pulls in Maven
 * {@code ArtifactVersion}, {@code IConfigurable} and {@code ForgeFeature.Bound} types that are not
 * on the shim compilation class path. The commonly queried metadata fields are exposed as plain
 * getters instead. Extension points, display tests and configs are recorded on the container; the
 * per-stage parallel dispatch and config-handler wiring of real Forge are not modelled here.</p>
 */
public class ModContainer {

    private final String modId;
    private IEventBus eventBus;
    private Object mod;
    private String displayName;
    private String versionString = "1.0.0";
    private String description = "";
    private ModLoadingStage stage = ModLoadingStage.CONSTRUCT;

    private final Map<Class<? extends IExtensionPoint<?>>, Supplier<?>> extensionPoints =
            new ConcurrentHashMap<>();
    private final List<ModConfig> configs = new ArrayList<>();

    /** Reflection-discovered scan data: annotated subscriber methods and the loaded mod classes. */
    private final Set<ModList.AnnotationData> scanAnnotations = new LinkedHashSet<>();
    private final Set<ModList.ClassData> scanClasses = new LinkedHashSet<>();

    public ModContainer(String modId, IEventBus eventBus) {
        this.modId = modId;
        this.eventBus = eventBus;
    }

    public String getModId() {
        return modId;
    }

    public String getNamespace() {
        return modId;
    }

    public String getDisplayName() {
        return displayName == null || displayName.isEmpty() ? modId : displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getVersionString() {
        return versionString;
    }

    public void setVersionString(String versionString) {
        if (versionString != null && !versionString.isEmpty()) {
            this.versionString = versionString;
        }
    }

    public String getDescription() {
        return description == null ? "" : description;
    }

    public void setDescription(String description) {
        this.description = description == null ? "" : description;
    }

    /**
     * Plain read-only snapshot of this container's metadata. Real Forge returns an
     * {@code IModInfo} here; the forgespi interface and its Maven {@code ArtifactVersion} /
     * {@code ForgeFeature.Bound} types are not modelled in this shim, so only the fields the
     * container already holds are exposed, as plain strings.
     */
    public ModInfo getModInfo() {
        return new ModInfo(modId, getDisplayName(), versionString, getDescription(), getNamespace(),
                getOwningFile());
    }

    /** Plain read-only snapshot of the owning file metadata (real Forge returns an {@code IModFileInfo}). */
    public OwningFileInfo getOwningFile() {
        return new OwningFileInfo(modId, versionString, "");
    }

    /**
     * Read-only metadata snapshot mirroring the fields of a real Forge {@code IModInfo}. The
     * forgespi interface and Maven version types are deliberately not implemented here; this record
     * carries only the plain-string fields available on the container.
     */
    public record ModInfo(String modId, String displayName, String versionString, String description,
                          String namespace, OwningFileInfo owningFile) {

        public String getModId() {
            return modId;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

        public String getNamespace() {
            return namespace;
        }

        public String getVersionString() {
            return versionString;
        }

        public OwningFileInfo getOwningFile() {
            return owningFile;
        }

        /** Reference SPI: version; the Maven {@code ArtifactVersion} type is blocked on this shim,
         *  so the plain version string is exposed here. */
        public String getVersion() {
            return versionString;
        }

        /** Reference SPI: mod dependencies; not modelled in this runtime. */
        public List<?> getDependencies() {
            return List.of();
        }

        /** Reference SPI: bound Forge features; not modelled in this runtime. */
        public List<?> getForgeFeatures() {
            return List.of();
        }

        /** Reference SPI: mod properties map. */
        public Map<String, Object> getModProperties() {
            return Map.of();
        }

        /** Reference SPI: update URL; blocked {@code URL} type, empty here. */
        public Optional<?> getUpdateURL() {
            return Optional.empty();
        }

        /** Reference SPI: mod URL; blocked {@code URL} type, empty here. */
        public Optional<?> getModURL() {
            return Optional.empty();
        }

        /** Reference SPI: logo file path; empty here. */
        public Optional<String> getLogoFile() {
            return Optional.empty();
        }

        /** Reference SPI: logo blur flag; {@code false} here. */
        public boolean getLogoBlur() {
            return false;
        }

        /** Reference SPI: {@code IConfigurable} handle; blocked type, {@code null} here. */
        public Object getConfig() {
            return null;
        }
    }

    /**
     * Read-only snapshot of the owning mod file, mirroring the plain-string fields of a real Forge
     * {@code IModFileInfo}. Language loaders, file properties, services and the underlying
     * {@code IModFile} handle are not modelled in this shim.
     */
    public record OwningFileInfo(String moduleName, String versionString, String license) {
    }

    public IEventBus getEventBus() {
        return eventBus;
    }

    public void setEventBus(IEventBus eventBus) {
        this.eventBus = eventBus;
    }

    public Object getMod() {
        return mod;
    }

    public void setMod(Object mod) {
        this.mod = mod;
    }

    /** Best-effort loading stage of this container (real Forge tracks it through each transition). */
    public ModLoadingStage getCurrentState() {
        return stage;
    }

    public void setCurrentState(ModLoadingStage stage) {
        if (stage != null) {
            this.stage = stage;
        }
    }

    /**
     * Registers an extension point on this container (Forge 1.21.1 shape). Stored for later lookup
     * via {@link #getCustomExtension(Class)}; extension points beyond display tests are not acted
     * on by the loader yet.
     */
    public <T extends Record & IExtensionPoint<T>> void registerExtensionPoint(
            Class<? extends IExtensionPoint<T>> extensionPointClass, Supplier<T> extensionSupplier) {
        if (extensionPointClass != null && extensionSupplier != null) {
            extensionPoints.put(extensionPointClass, extensionSupplier);
        }
    }

    @SuppressWarnings("unchecked")
    public <T extends Record> Optional<T> getCustomExtension(Class<? extends IExtensionPoint<T>> type) {
        Supplier<?> supplier = extensionPoints.get(type);
        if (supplier == null) {
            return Optional.empty();
        }
        Object resolved = supplier.get();
        if (resolved != null) {
            extensionPoints.put((Class<? extends IExtensionPoint<?>>) type, () -> resolved);
        }
        return resolved != null && type.isInstance(resolved) ? Optional.of((T) resolved)
                : Optional.empty();
    }

    public void registerDisplayTest(IExtensionPoint.DisplayTest displayTest) {
        if (displayTest != null) {
            extensionPoints.put(IExtensionPoint.DisplayTest.class, () -> displayTest);
        }
    }

    public void registerDisplayTest(Supplier<IExtensionPoint.DisplayTest> displayTest) {
        if (displayTest != null) {
            extensionPoints.put(IExtensionPoint.DisplayTest.class, displayTest);
        }
    }

    public void registerDisplayTest(String version, BiPredicate<String, Boolean> remoteVersionTest) {
        registerDisplayTest(new IExtensionPoint.DisplayTest(version, remoteVersionTest));
    }

    public void registerDisplayTest(Supplier<String> suppliedVersion,
                                    BiPredicate<String, Boolean> remoteVersionTest) {
        registerDisplayTest(new IExtensionPoint.DisplayTest(suppliedVersion, remoteVersionTest));
    }

    /** Records a config on this container (real Forge also attaches a config handler). */
    public void addConfig(ModConfig config) {
        if (config != null && !configs.contains(config)) {
            configs.add(config);
        }
    }

    public List<ModConfig> getConfigs() {
        return new ArrayList<>(configs);
    }

    /** Reflection-discovered annotations on this mod's subscriber methods (reference: scan-data annotations). */
    public Set<ModList.AnnotationData> getScanAnnotations() {
        return new LinkedHashSet<>(scanAnnotations);
    }

    /** Reflection-discovered classes belonging to this mod (reference: scan-data classes). */
    public Set<ModList.ClassData> getScanClasses() {
        return new LinkedHashSet<>(scanClasses);
    }

    void recordScanAnnotation(ModList.AnnotationData annotation) {
        if (annotation != null) {
            scanAnnotations.add(annotation);
        }
    }

    void recordScanClass(ModList.ClassData classData) {
        if (classData != null) {
            scanClasses.add(classData);
        }
    }

    /**
     * Dispatches a config lifecycle event to this container's config handler. The shim records
     * configs but does not keep a registered handler; this method is kept for API parity.
     */
    public void dispatchConfigEvent(IConfigEvent event) {
        // No-op: config handler consumer is not wired in this lane.
    }

    /** Real Forge matches a container against its constructed mod instance. */
    public boolean matches(Object other) {
        return mod != null && mod.equals(other);
    }
}
