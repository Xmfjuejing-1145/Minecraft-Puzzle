/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package forgedemo;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Independent MOD-bus subscriber for the Forge creative-tab contents event.
 *
 * <p>Appends the demo item to every built tab and logs one line per tab (tabs already seen are
 * skipped so the chat/log does not flood). Registered through
 * {@code @Mod.EventBusSubscriber(bus = MOD)}, the same way {@link ForgeDemo.ModBusSubscriber} is.</p>
 */
@Mod.EventBusSubscriber(modid = "forgedemo", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ForgeDemoCreativeTabEvents {

    /** Tabs already reported on; keyed by {@code ResourceKey} when available, else the tab itself. */
    private static final Set<Object> SEEN_TABS = new LinkedHashSet<>();

    private ForgeDemoCreativeTabEvents() {
    }

    @SubscribeEvent
    public static void onBuildContents(BuildCreativeModeTabContentsEvent event) {
        event.accept(ForgeDemo.PUZZLE_FORGE_ITEM);
        Object identity = event.getTabKey() != null ? event.getTabKey() : event.getTab();
        if (!SEEN_TABS.add(identity)) {
            return;
        }
        System.out.println("[ForgeDemo] creative tab contents event (forgedemo)");
    }
}
