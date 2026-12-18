/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.fml;

import net.minecraftforge.eventbus.api.IEventBus;

/**
 * Minimal Forge mod container: mod id, its own event bus and the constructed mod instance.
 *
 * <p>Unlike real Forge, this shim deliberately does <em>not</em> implement
 * {@code net.minecraftforge.forgespi.language.IModInfo}: that interface pulls in Maven
 * {@code ArtifactVersion}, {@code IConfigurable} and {@code ForgeFeature.Bound} types that are not
 * on the shim compilation class path. The commonly queried metadata fields are exposed as plain
 * getters instead.</p>
 */
public class ModContainer {

    private final String modId;
    private IEventBus eventBus;
    private Object mod;
    private String displayName;
    private String versionString = "1.0.0";
    private String description = "";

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
     * Shim placeholder for the owning mod metadata. Real Forge returns an {@code IModInfo} here;
     * the type is not modelled in this shim, so callers must null-check.
     */
    public Object getModInfo() {
        return null;
    }

    /** Shim placeholder for the owning file info (real Forge returns {@code IModFileInfo}); null. */
    public Object getOwningFile() {
        return null;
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
}
