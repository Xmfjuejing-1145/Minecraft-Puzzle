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
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge item-toss event (1.21.1 shape).
 *
 * <p>Fired when a player drops an item into the world; cancelling keeps it in the inventory. The
 * Architectury bridge maps this to {@code PlayerEvent.DROP_ITEM} ({@code drop(player, entity)}).</p>
 */
@Cancelable
public class ItemTossEvent extends Event {

    private final Player player;
    private final ItemEntity itemEntity;

    public ItemTossEvent(Player player, ItemEntity itemEntity) {
        this.player = player;
        this.itemEntity = itemEntity;
    }

    public Player getPlayer() {
        return player;
    }

    public ItemEntity getEntity() {
        return itemEntity;
    }
}
