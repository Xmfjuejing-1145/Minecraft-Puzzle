/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package forgedemo;

import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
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
        System.out.println("[ForgeDemo] constructed");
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
}