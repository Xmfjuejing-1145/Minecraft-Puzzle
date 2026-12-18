/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package forgedemo;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** A Forge-format mod: DeferredRegister + mod-bus lifecycle + shared game-bus events. */
@Mod("forgedemo")
public final class ForgeDemo {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, "forgedemo");
    public static final RegistryObject<Item> PUZZLE_FORGE_ITEM =
            ITEMS.register("puzzle_forge_item", () -> new Item(new Item.Properties()));

    public ForgeDemo() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modBus);
        modBus.addListener(this::commonSetup);
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ServerStartedEvent.class,
                event -> System.out.println("[ForgeDemo] server started, item="
                        + PUZZLE_FORGE_ITEM.getId()));

        // F1: priority ordering — HIGHEST must run before LOWEST.
        PrioritySubscriber prioritySubscriber = new PrioritySubscriber();
        modBus.register(prioritySubscriber);
        modBus.post(new PriorityDemoEvent());

        // F1: @Cancelable event — after canceling, only receiveCanceled=true listeners receive it.
        CancelableSubscriber cancelableSubscriber = new CancelableSubscriber();
        modBus.register(cancelableSubscriber);
        modBus.post(new CancelableDemoEvent());

        // F1: unregister — the second post must not reach the subscriber again.
        UnregisterSubscriber unregisterSubscriber = new UnregisterSubscriber();
        modBus.register(unregisterSubscriber);
        modBus.post(new UnregisterDemoEvent());
        modBus.unregister(unregisterSubscriber);
        modBus.post(new UnregisterDemoEvent());

        // F1: DistExecutor client branch runs on the client only.
        DistExecutor.runWhenOn(Dist.CLIENT, () -> () ->
                System.out.println("[ForgeDemo] DistExecutor client branch executed"));

        registerServerBridgeProbes();

        System.out.println("[ForgeDemo] constructed");
    }

    /**
     * F2 acceptance probes: one line per bridged server-side event. Every probe logs only its first
     * occurrence so a long test run does not flood the log.
     */
    private static void registerServerBridgeProbes() {
        AtomicBoolean serverTick = new AtomicBoolean();
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                TickEvent.ServerTickEvent.Post.class, event -> {
                    if (serverTick.compareAndSet(false, true)) {
                        System.out.println("[ForgeDemo] server tick");
                    }
                });

        AtomicBoolean levelTick = new AtomicBoolean();
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                TickEvent.LevelTickEvent.Post.class, event -> {
                    if (levelTick.compareAndSet(false, true)) {
                        System.out.println("[ForgeDemo] level tick");
                    }
                });

        AtomicBoolean playerTick = new AtomicBoolean();
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                TickEvent.PlayerTickEvent.Post.class, event -> {
                    if (playerTick.compareAndSet(false, true)) {
                        System.out.println("[ForgeDemo] player tick");
                    }
                });

        AtomicBoolean tagsUpdated = new AtomicBoolean();
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                TagsUpdatedEvent.class, event -> {
                    if (tagsUpdated.compareAndSet(false, true)) {
                        System.out.println("[ForgeDemo] tags updated");
                    }
                });

        AtomicBoolean commands = new AtomicBoolean();
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                RegisterCommandsEvent.class, event -> {
                    if (commands.compareAndSet(false, true)) {
                        System.out.println("[ForgeDemo] commands registering");
                    }
                });

        // Player join/leave: only fire once a player actually connects.
        AtomicBoolean loggedIn = new AtomicBoolean();
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                PlayerEvent.PlayerLoggedInEvent.class, event -> {
                    if (loggedIn.compareAndSet(false, true)) {
                        System.out.println("[ForgeDemo] player logged in");
                    }
                });

        // Sanity probes for the injected entity/block hooks: capped so combat cannot flood the log.
        java.util.concurrent.atomic.AtomicInteger hurtLogs = new java.util.concurrent.atomic.AtomicInteger();
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                LivingHurtEvent.class, event -> {
                    if (hurtLogs.getAndIncrement() < 3) {
                        System.out.println("[ForgeDemo] living hurt, amount=" + event.getAmount());
                    }
                });
        java.util.concurrent.atomic.AtomicInteger breakLogs = new java.util.concurrent.atomic.AtomicInteger();
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false,
                BlockEvent.BreakEvent.class, event -> {
                    if (breakLogs.getAndIncrement() < 3) {
                        System.out.println("[ForgeDemo] block break at " + event.getPos());
                    }
                });
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        System.out.println("[ForgeDemo] common setup, item present=" + PUZZLE_FORGE_ITEM.isPresent());
    }

    /** Static subscriber on the mod bus. */
    @Mod.EventBusSubscriber(modid = "forgedemo", bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBusSubscriber {
        private ModBusSubscriber() {
        }

        @SubscribeEvent
        public static void onLoadComplete(FMLLoadCompleteEvent event) {
            System.out.println("[ForgeDemo] load complete (MOD bus subscriber)");
            System.out.println("[ForgeDemo] registry lookup="
                    + ForgeRegistries.ITEMS.getValue(PUZZLE_FORGE_ITEM.getId()));
        }
    }

    /** Static subscriber on the shared game bus. */
    @Mod.EventBusSubscriber(modid = "forgedemo")
    public static final class GameBusSubscriber {
        private GameBusSubscriber() {
        }

        @SubscribeEvent
        public static void onServerStarted(ServerStartedEvent event) {
            System.out.println("[ForgeDemo] game-bus subscriber saw server started");
        }
    }

    /** F1: two @SubscribeEvent methods at opposite priorities on the same event. */
    static final class PrioritySubscriber {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onHigh(PriorityDemoEvent event) {
            System.out.println("[ForgeDemo] priority HIGHEST handler ran");
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onLow(PriorityDemoEvent event) {
            System.out.println("[ForgeDemo] priority LOWEST handler ran");
        }
    }

    /** F1: cancels the event; one listener ignores canceled events, one receives them. */
    static final class CancelableSubscriber {
        @SubscribeEvent(priority = EventPriority.HIGH)
        public void cancel(CancelableDemoEvent event) {
            System.out.println("[ForgeDemo] cancelable handler cancels event");
            event.cancel();
        }

        @SubscribeEvent
        public void nonReceiving(CancelableDemoEvent event) {
            System.out.println("[ForgeDemo] cancelable listener (receiveCanceled=false) saw event");
        }

        @SubscribeEvent(receiveCanceled = true)
        public void receiving(CancelableDemoEvent event) {
            System.out.println("[ForgeDemo] cancelable listener (receiveCanceled=true) still received canceled event");
        }
    }

    /** F1: removed via unregister before the second post. */
    static final class UnregisterSubscriber {
        @SubscribeEvent
        public void onEvent(UnregisterDemoEvent event) {
            System.out.println("[ForgeDemo] unregistered listener received first post");
        }
    }
}
