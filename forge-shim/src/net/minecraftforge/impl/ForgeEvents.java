/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.LogicalSide;

/**
 * Bridges Puzzle lifecycle / game-loop hooks into Forge's shared game event bus.
 *
 * <p>Every entry point is called from injected vanilla bytecode (see
 * {@code dev.puzzle.compat.TickEventsCompat}, {@code GameEventCompat},
 * {@code ForgeServerPlayerEventCompat}, {@code ForgeTagsUpdatedCompat}) and must never throw:
 * a failure inside a mod listener is reported and swallowed so the game loop keeps going.</p>
 */
public final class ForgeEvents {

    private static final boolean DEBUG = Boolean.getBoolean("puzzle.debug.forge");
    /** Dispatchers that already received {@code RegisterCommandsEvent} (see {@link #registerCommands}). */
    private static final java.util.Set<CommandDispatcher<CommandSourceStack>> COMMANDS_FIRED =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private ForgeEvents() {
    }

    private static void report(String what, Throwable failure) {
        System.out.println("[Puzzle] forge " + what + " bridge failed: " + failure);
    }

    // ---- server lifecycle ----

    public static void serverAboutToStart(Object server) {
        try {
            MinecraftForge.EVENT_BUS.post(new ServerAboutToStartEvent((MinecraftServer) server));
        } catch (Throwable failure) {
            report("ServerAboutToStartEvent", failure);
        }
    }

    public static void serverStarting(Object server) {
        try {
            MinecraftForge.EVENT_BUS.post(new ServerStartingEvent((MinecraftServer) server));
        } catch (Throwable failure) {
            report("ServerStartingEvent", failure);
        }
    }

    public static void serverStarted(Object server) {
        try {
            MinecraftForge.EVENT_BUS.post(new ServerStartedEvent((MinecraftServer) server));
        } catch (Throwable failure) {
            report("ServerStartedEvent", failure);
        }
    }

    public static void serverStopping(Object server) {
        try {
            MinecraftForge.EVENT_BUS.post(new ServerStoppingEvent((MinecraftServer) server));
        } catch (Throwable failure) {
            report("ServerStoppingEvent", failure);
        }
    }

    public static void serverStopped(Object server) {
        try {
            MinecraftForge.EVENT_BUS.post(new ServerStoppedEvent((MinecraftServer) server));
        } catch (Throwable failure) {
            report("ServerStoppedEvent", failure);
        }
    }

    // ---- ticks (client tick keeps its own Fabric bridge) ----

    public static void clientTickPre() {
        try {
            MinecraftForge.EVENT_BUS.post(new TickEvent.ClientTickEvent.Pre());
        } catch (Throwable failure) {
            report("ClientTickEvent.Pre", failure);
        }
    }

    public static void clientTickPost() {
        try {
            MinecraftForge.EVENT_BUS.post(new TickEvent.ClientTickEvent.Post());
        } catch (Throwable failure) {
            report("ClientTickEvent.Post", failure);
        }
    }

    public static void preServerTick(Object server) {
        if (!(server instanceof MinecraftServer mcServer)) {
            return;
        }
        try {
            MinecraftForge.EVENT_BUS.post(new TickEvent.ServerTickEvent.Pre(() -> true, mcServer));
        } catch (Throwable failure) {
            report("ServerTickEvent.Pre", failure);
        }
    }

    public static void postServerTick(Object server) {
        if (!(server instanceof MinecraftServer mcServer)) {
            return;
        }
        try {
            MinecraftForge.EVENT_BUS.post(new TickEvent.ServerTickEvent.Post(() -> true, mcServer));
        } catch (Throwable failure) {
            report("ServerTickEvent.Post", failure);
        }
    }

    public static void preLevelTick(Level level) {
        try {
            MinecraftForge.EVENT_BUS.post(new TickEvent.LevelTickEvent.Pre(
                    LogicalSide.SERVER, level, () -> true));
        } catch (Throwable failure) {
            report("LevelTickEvent.Pre", failure);
        }
    }

    public static void postLevelTick(Level level) {
        try {
            MinecraftForge.EVENT_BUS.post(new TickEvent.LevelTickEvent.Post(
                    LogicalSide.SERVER, level, () -> true));
        } catch (Throwable failure) {
            report("LevelTickEvent.Post", failure);
        }
    }

    public static void prePlayerTick(Player player) {
        try {
            MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent.Pre(player));
        } catch (Throwable failure) {
            report("PlayerTickEvent.Pre", failure);
        }
    }

    public static void postPlayerTick(Player player) {
        try {
            MinecraftForge.EVENT_BUS.post(new TickEvent.PlayerTickEvent.Post(player));
        } catch (Throwable failure) {
            report("PlayerTickEvent.Post", failure);
        }
    }

    // ---- entities ----

    /** Returns the (possibly mod-adjusted) damage amount so the patch can store it back. */
    public static float onLivingHurt(LivingEntity entity, DamageSource source, float amount) {
        try {
            LivingHurtEvent event = new LivingHurtEvent(entity, source, amount);
            MinecraftForge.EVENT_BUS.post(event);
            return event.isCanceled() ? 0.0F : event.getAmount();
        } catch (Throwable failure) {
            report("LivingHurtEvent", failure);
            return amount;
        }
    }

    public static void onLivingDeath(LivingEntity entity, DamageSource source) {
        try {
            MinecraftForge.EVENT_BUS.post(new LivingDeathEvent(entity, source));
        } catch (Throwable failure) {
            report("LivingDeathEvent", failure);
        }
    }

    // ---- blocks / interaction ----

    /** Returns {@code true} when a mod cancelled the block break. */
    public static boolean onBlockBreak(Level level, Player player, BlockPos pos, BlockState state) {
        try {
            BlockEvent.BreakEvent event = new BlockEvent.BreakEvent(level, pos, state, player);
            MinecraftForge.EVENT_BUS.post(event);
            return event.isCanceled();
        } catch (Throwable failure) {
            report("BlockEvent.BreakEvent", failure);
            return false;
        }
    }

    /** Returns {@code true} when a mod vetoed the right click on an item. */
    public static boolean rightClickItem(ItemStack stack, Player player, InteractionHand hand) {
        try {
            PlayerInteractEvent.RightClickItem event = new PlayerInteractEvent.RightClickItem(player, hand);
            MinecraftForge.EVENT_BUS.post(event);
            return event.isCanceled();
        } catch (Throwable failure) {
            report("PlayerInteractEvent.RightClickItem", failure);
            return false;
        }
    }

    /** Returns {@code true} when a mod vetoed the right click on a block. */
    public static boolean rightClickBlock(ItemStack stack, Player player, BlockHitResult hit,
                                          InteractionHand hand) {
        if (hit == null) {
            return false;
        }
        try {
            PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(
                    player, hand == null ? InteractionHand.MAIN_HAND : hand, hit.getBlockPos(), hit);
            MinecraftForge.EVENT_BUS.post(event);
            return event.isCanceled()
                    || event.getUseBlock() == net.minecraftforge.eventbus.api.Event.Result.DENY
                    || event.getUseItem() == net.minecraftforge.eventbus.api.Event.Result.DENY;
        } catch (Throwable failure) {
            report("PlayerInteractEvent.RightClickBlock", failure);
            return false;
        }
    }

    // ---- players ----

    public static void playerLoggedIn(ServerPlayer player) {
        if (player == null) {
            return;
        }
        try {
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
        } catch (Throwable failure) {
            report("PlayerLoggedInEvent", failure);
        }
    }

    public static void playerLoggedOut(ServerPlayer player) {
        if (player == null) {
            return;
        }
        try {
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
        } catch (Throwable failure) {
            report("PlayerLoggedOutEvent", failure);
        }
    }

    // ---- data ----

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher,
                                        Commands.CommandSelection selection,
                                        CommandBuildContext context) {
        if (dispatcher == null) {
            return;
        }
        // Two call sites reach this method: the vanilla Commands constructor (Forge's own hook
        // point, fires during server/level startup) and Puzzle's Fabric command callback (fires
        // again on every player join). Forge fires RegisterCommandsEvent exactly once per
        // dispatcher, so dedupe by instance instead of adding another global "fired" flag.
        synchronized (COMMANDS_FIRED) {
            if (!COMMANDS_FIRED.add(dispatcher)) {
                return;
            }
        }
        try {
            MinecraftForge.EVENT_BUS.post(new RegisterCommandsEvent(dispatcher, selection, context));
        } catch (Throwable failure) {
            report("RegisterCommandsEvent", failure);
        }
    }

    /** Called from the vanilla {@code Commands} constructor, mirroring Forge's CommandsConstructed. */
    public static void commandsConstructed(Commands commands, Commands.CommandSelection selection,
                                           CommandBuildContext context) {
        if (commands == null) {
            return;
        }
        try {
            registerCommands(commands.getDispatcher(), selection, context);
        } catch (Throwable failure) {
            report("RegisterCommandsEvent(constructed)", failure);
        }
    }

    /**
     * @param resources the {@code ReloadableServerResources} instance whose tags were just updated
     *                  (the registry access is recovered from its {@code registries} field).
     */
    public static void onTagsUpdated(Object resources) {
        try {
            // Cheap early-out: nothing to do while no mod listens for tags (keeps registry
            // reflection off the world-load path). listenerCount is an implementation method,
            // not part of Forge's IEventBus.
            if (MinecraftForge.EVENT_BUS instanceof net.minecraftforge.eventbus.EventBus bus
                    && bus.listenerCount(TagsUpdatedEvent.class) == 0) {
                return;
            }
        } catch (Throwable ignored) {
            // fall through: post anyway
        }
        try {
            MinecraftForge.EVENT_BUS.post(new TagsUpdatedEvent(registryAccessOf(resources), false,
                    "client".equals(System.getProperty("puzzle.side"))));
        } catch (Throwable failure) {
            report("TagsUpdatedEvent", failure);
        }
    }

    private static RegistryAccess registryAccessOf(Object resources) {
        if (resources == null) {
            return null;
        }
        try {
            java.lang.reflect.Field field = resources.getClass().getDeclaredField("registries");
            field.setAccessible(true);
            Object layered = field.get(resources);
            if (layered == null) {
                return null;
            }
            java.lang.reflect.Method composite = layered.getClass().getMethod("compositeAccess");
            composite.setAccessible(true);
            return (RegistryAccess) composite.invoke(layered);
        } catch (Throwable failure) {
            if (DEBUG) {
                System.out.println("[Puzzle] tags updated without registry access: " + failure);
            }
            return null;
        }
    }
}