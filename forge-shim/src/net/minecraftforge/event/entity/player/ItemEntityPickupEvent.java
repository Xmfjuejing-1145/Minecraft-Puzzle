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
package net.minecraftforge.event.entity.player;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge item-pickup events (1.21.1 shape).
 *
 * <p>{@link Pre} mirrors the NeoForge {@code ItemEntityPickupEvent.Pre} (a false predicate stops
 * the pickup); {@link Post} mirrors {@code ItemEntityPickupEvent.Post} (the item was added to the
 * inventory). The Architectury bridge maps them to {@code PlayerEvent.PICKUP_ITEM_PRE} /
 * {@code PICKUP_ITEM_POST}.</p>
 */
public abstract class ItemEntityPickupEvent extends Event {

    private final Player player;
    private final ItemEntity itemEntity;
    private final ItemStack stack;

    protected ItemEntityPickupEvent(Player player, ItemEntity itemEntity, ItemStack stack) {
        this.player = player;
        this.itemEntity = itemEntity;
        this.stack = stack;
    }

    public Player getPlayer() {
        return player;
    }

    public ItemEntity getItemEntity() {
        return itemEntity;
    }

    public ItemStack getStack() {
        return stack;
    }

    /** Pre-pickup predicate: cancelling prevents the pickup. */
    @Cancelable
    public static class Pre extends ItemEntityPickupEvent {

        public Pre(Player player, ItemEntity itemEntity, ItemStack stack) {
            super(player, itemEntity, stack);
        }
    }

    /** Post-pickup notification after the item entered the inventory. */
    public static class Post extends ItemEntityPickupEvent {

        public Post(Player player, ItemEntity itemEntity, ItemStack stack) {
            super(player, itemEntity, stack);
        }
    }
}
