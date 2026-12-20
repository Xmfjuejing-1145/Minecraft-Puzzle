/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 *
 * Commercial license: see COMMERCIAL.md.
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
package net.minecraftforge.items.wrapper;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

/**
 * Forge 1.21.1 {@code net.minecraftforge.items.wrapper.PlayerMainInvWrapper}: {@link InvWrapper}
 * restricted to a player's main inventory ({@code Inventory.items}, 36 slots — hotbar 0-8 followed
 * by the main backpack slots; the armor and off-hand compartments are excluded).
 *
 * <p>Used as the fallback {@code ForgeCapabilities.ITEM_HANDLER} view of a player when no
 * capability provider has been attached to the player object (see
 * {@link net.minecraftforge.items.ItemHandlerHelper#giveItemToPlayer}).</p>
 *
 * <p><b>诚实限制</b>：Forge 在插入/抽取后会通过玩家容器菜单广播变更并触发
 * {@code PlayerContainerEvent}；本 lane 只调用 {@link Inventory#setChanged()} 标记变更，不广播菜单、
 * 不发容器事件。</p>
 */
public class PlayerMainInvWrapper extends InvWrapper {

    private final int mainSize;

    public PlayerMainInvWrapper(Player player) {
        this(player.getInventory());
    }

    /**
     * Inventory-backed constructor (the {@link Player} overload delegates here). Kept package-visible
     * so the wrapper can be exercised without a live player instance.
     */
    PlayerMainInvWrapper(Inventory inventory) {
        super(inventory);
        this.mainSize = inventory.items.size();
    }

    @Override
    public int getSlots() {
        return mainSize;
    }

    @Override
    public int getSlotLimit(int slot) {
        return Math.min(64, getInv().getMaxStackSize());
    }
}