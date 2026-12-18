/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.client.event;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraftforge.eventbus.api.Event;

/**
 * Fired for different client connectivity events.
 *
 * <p>Shape mirrors Forge 1.21.1 ({@code forge-1.21.1-52.1.21}): {@link LoggingIn},
 * {@link LoggingOut} and {@link Clone}. Events are posted to {@code MinecraftForge.EVENT_BUS}
 * on the logical client only.</p>
 */
public abstract class ClientPlayerNetworkEvent extends Event {

    private final MultiPlayerGameMode multiPlayerGameMode;
    private final LocalPlayer player;
    private final Connection connection;

    protected ClientPlayerNetworkEvent(final MultiPlayerGameMode multiPlayerGameMode,
                                       final LocalPlayer player, final Connection connection) {
        this.multiPlayerGameMode = multiPlayerGameMode;
        this.player = player;
        this.connection = connection;
    }

    /** {@return the multiplayer game mode controller for the player}. */
    public MultiPlayerGameMode getMultiPlayerGameMode() {
        return multiPlayerGameMode;
    }

    /** {@return the player instance}. */
    public LocalPlayer getPlayer() {
        return player;
    }

    /** {@return the network connection for the player}. */
    public Connection getConnection() {
        return connection;
    }

    /**
     * Fired when the client player logs in to the server. The player should be initialized.
     * Not cancellable.
     */
    public static class LoggingIn extends ClientPlayerNetworkEvent {

        public LoggingIn(final MultiPlayerGameMode controller, final LocalPlayer player,
                         final Connection networkManager) {
            super(controller, player, networkManager);
        }
    }

    /**
     * Fired when the client player logs out. This event may also fire when a new integrated
     * server is being created. The arguments may be {@code null} in those situations.
     * Not cancellable.
     */
    public static class LoggingOut extends ClientPlayerNetworkEvent {

        public LoggingOut(final MultiPlayerGameMode controller, final LocalPlayer player,
                          final Connection networkManager) {
            super(controller, player, networkManager);
        }

        @Override
        public MultiPlayerGameMode getMultiPlayerGameMode() {
            return super.getMultiPlayerGameMode();
        }

        @Override
        public LocalPlayer getPlayer() {
            return super.getPlayer();
        }

        @Override
        public Connection getConnection() {
            return super.getConnection();
        }
    }

    /**
     * Fired when the client player respawns, creating a new player instance to replace the old
     * player instance. Not cancellable.
     */
    public static class Clone extends ClientPlayerNetworkEvent {

        private final LocalPlayer oldPlayer;

        public Clone(final MultiPlayerGameMode pc, final LocalPlayer oldPlayer,
                     final LocalPlayer newPlayer, final Connection networkManager) {
            super(pc, newPlayer, networkManager);
            this.oldPlayer = oldPlayer;
        }

        /** {@return the previous player instance}. */
        public LocalPlayer getOldPlayer() {
            return oldPlayer;
        }

        /** {@return the newly created player instance}. */
        public LocalPlayer getNewPlayer() {
            return super.getPlayer();
        }

        @Override
        public LocalPlayer getPlayer() {
            return super.getPlayer();
        }
    }
}
