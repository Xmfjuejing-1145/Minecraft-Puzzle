/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.impl;

import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.MutableHashedLinkedMap;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.EventBus;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;

/**
 * Replaces the Forge patch that fires {@link BuildCreativeModeTabContentsEvent} per creative tab.
 *
 * <p>Called from the same runtime patch point as the NeoForge driver ({@code CreativeTabGuard}).
 * The event is an {@code IModBusEvent}, so it is delivered to every Forge mod's own MOD bus. Mods
 * with no listener for this event are counted up front and skipped without touching the contents
 * list.</p>
 *
 * <p>Entries are mirrored into a {@link MutableHashedLinkedMap} (insertion order preserved). After
 * the event posts, the original list is rewritten in map order: removed entries are dropped and
 * appended entries follow, while the list instance itself is kept so vanilla references stay
 * valid.</p>
 */
public final class ForgeCreativeTabDriver {

    private ForgeCreativeTabDriver() {
    }

    /**
     * Fires the creative-tab contents event for one tab.
     *
     * @param tab        the tab being built
     * @param parameters the display parameters passed to {@code buildContents} (may be null)
     * @param contents   the tab's current item list; mutated in place
     */
    public static void fire(CreativeModeTab tab, CreativeModeTab.ItemDisplayParameters parameters,
                            List<ItemStack> contents) {
        if (tab == null || contents == null) {
            return;
        }

        List<ModContainer> containers = ModList.get().getMods();
        int listeners = 0;
        for (ModContainer container : containers) {
            IEventBus bus = container.getEventBus();
            if (bus instanceof EventBus eventBus) {
                listeners += eventBus.listenerCount(BuildCreativeModeTabContentsEvent.class);
            }
        }
        // Zero listeners: leave the list exactly as we found it.
        if (listeners == 0) {
            return;
        }

        ResourceKey<CreativeModeTab> tabKey = BuiltInRegistries.CREATIVE_MODE_TAB
                .getResourceKey(tab).orElse(null);

        MutableHashedLinkedMap<ItemStack, Object> entries = new MutableHashedLinkedMap<>();
        for (ItemStack stack : contents) {
            if (stack != null && !stack.isEmpty()) {
                entries.put(stack, "PARENT_AND_SEARCH_TABS");
            }
        }

        BuildCreativeModeTabContentsEvent event =
                new BuildCreativeModeTabContentsEvent(tab, tabKey, parameters, entries);

        for (ModContainer container : containers) {
            IEventBus bus = container.getEventBus();
            if (bus == null) {
                continue;
            }
            try {
                bus.post(event);
            } catch (Throwable failure) {
                System.out.println("[Puzzle] creative tab event failed for " + container.getModId()
                        + ": " + failure);
            }
        }

        // Write back in map order, keeping the original list instance.
        contents.clear();
        for (Map.Entry<ItemStack, Object> entry : entries) {
            contents.add(entry.getKey());
        }
    }
}
