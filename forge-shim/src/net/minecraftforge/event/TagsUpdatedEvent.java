/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.event;

import net.minecraft.core.RegistryAccess;
import net.minecraftforge.eventbus.api.Event;

/**
 * Fired after a tag reload so mods can react to (or force) a data reload.
 *
 * <p>Forge fires it from {@code ReloadableServerResources.updateRegistryTags}; Puzzle hooks the
 * same method. When the registry access cannot be recovered {@link #getRegistryAccess()} may be
 * {@code null} — callers should null-check it.</p>
 */
public class TagsUpdatedEvent extends Event {

    private final RegistryAccess registryAccess;
    private final UpdateCause updateCause;
    private final boolean integratedServer;

    public TagsUpdatedEvent(RegistryAccess registryAccess, boolean fromClientPacket,
                            boolean isIntegratedServerConnection) {
        this.registryAccess = registryAccess;
        this.updateCause = fromClientPacket ? UpdateCause.CLIENT_DATA_LOAD : UpdateCause.SERVER_DATA_LOAD;
        this.integratedServer = isIntegratedServerConnection;
    }

    public RegistryAccess getRegistryAccess() {
        return registryAccess;
    }

    public UpdateCause getUpdateCause() {
        return updateCause;
    }

    public boolean shouldUpdateStaticData() {
        return updateCause != UpdateCause.CLIENT_DATA_LOAD;
    }

    /** {@code true} when the tag update happened on an integrated (singleplayer/LAN) server. */
    public boolean isIntegratedServer() {
        return integratedServer;
    }

    public enum UpdateCause {
        SERVER_DATA_LOAD,
        CLIENT_DATA_LOAD
    }
}