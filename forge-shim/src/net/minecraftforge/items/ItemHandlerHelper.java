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
package net.minecraftforge.items;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.impl.CapabilityAttachBridge;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

/**
 * Helpers for working with {@link IItemHandler} instances (Forge 1.21.1 {@code ItemHandlerHelper}).
 */
public final class ItemHandlerHelper {

    private ItemHandlerHelper() {
    }

    /** Insert {@code stack} across every slot in order; returns the leftover. */
    public static ItemStack insertItem(IItemHandler handler, ItemStack stack, boolean simulate) {
        if (handler == null || stack.isEmpty()) {
            return stack;
        }
        for (int slot = 0; slot < handler.getSlots() && !stack.isEmpty(); slot++) {
            stack = handler.insertItem(slot, stack, simulate);
        }
        return stack;
    }

    /** Whether the two stacks can stack together (same item, components and max stack size). */
    public static boolean canItemStacksStack(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return ItemStack.isSameItemSameComponents(a, b) && a.getMaxStackSize() == b.getMaxStackSize();
    }

    /** Copy {@code stack} with a forced count. */
    public static ItemStack copyStackWithSize(ItemStack stack, int size) {
        return stack.copyWithCount(size);
    }

    /**
     * Insert {@code stack}, preferring slots that already hold a compatible stack before empty
     * slots. Returns the leftover.
     */
    public static ItemStack insertItemStacked(IItemHandler handler, ItemStack stack, boolean simulate) {
        if (handler == null || stack.isEmpty()) {
            return stack;
        }
        // Pass 1: top up existing compatible stacks.
        for (int slot = 0; slot < handler.getSlots() && !stack.isEmpty(); slot++) {
            ItemStack existing = handler.getStackInSlot(slot);
            if (!existing.isEmpty() && canItemStacksStack(existing, stack)) {
                stack = handler.insertItem(slot, stack, simulate);
            }
        }
        // Pass 2: fill remaining empty slots.
        for (int slot = 0; slot < handler.getSlots() && !stack.isEmpty(); slot++) {
            if (handler.getStackInSlot(slot).isEmpty()) {
                stack = handler.insertItem(slot, stack, simulate);
            }
        }
        return stack;
    }

    /**
     * Give {@code stack} to the player: insert it into the player's item handler (a provider
     * attached to the player under {@code ForgeCapabilities.ITEM_HANDLER} when present, otherwise
     * the main-inventory {@link PlayerMainInvWrapper}: compatible stacks are topped up first, then
     * empty slots are filled). Any leftover that does not fit is dropped into the world through
     * {@link Player#drop(ItemStack, boolean)}.
     *
     * <p>The caller is expected to run this on the server side (vanilla {@code Player#drop} is a
     * server-side action). An empty stack or a {@code null} player is ignored.</p>
     */
    public static void giveItemToPlayer(Player player, ItemStack stack) {
        giveItemToPlayer(player, stack, -1);
    }

    /**
     * Overload carrying Forge's leftover-slot hint (the slot the remainder was meant to go to).
     * The hint does not change the routing in this implementation: remainder handling always falls
     * through {@link Player#drop(ItemStack, boolean)}, mirroring Forge's behaviour of dropping
     * whatever the inventory refused.
     */
    public static void giveItemToPlayer(Player player, ItemStack stack, int leftoverSlot) {
        if (player == null || stack == null || stack.isEmpty()) {
            return;
        }
        IItemHandler handler = null;
        LazyOptional<IItemHandler> attached = CapabilityAttachBridge.resolve(
                player, ForgeCapabilities.ITEM_HANDLER, null);
        if (attached != null && attached.isPresent()) {
            handler = attached.orElse(null);
        }
        if (handler == null) {
            handler = new PlayerMainInvWrapper(player);
        }
        ItemStack remainder = insertItemStacked(handler, stack, false);
        if (!remainder.isEmpty()) {
            player.drop(remainder, false);
        }
    }

    /**
     * Redstone-level strength of the inventory: 0 when empty, up to 15 scaled by the occupied
     * stack fraction (real Forge formula).
     */
    public static int calcRedstoneFromInventory(IItemHandler handler) {
        if (handler == null) {
            return 0;
        }
        int slots = handler.getSlots();
        if (slots == 0) {
            return 0;
        }
        float filled = 0;
        int stacks = 0;
        for (int slot = 0; slot < slots; slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) {
                filled += (float) stack.getCount() / stack.getMaxStackSize();
                stacks++;
            }
        }
        if (stacks == 0) {
            return 0;
        }
        return Math.round(filled / slots * 14) + 1;
    }
}
