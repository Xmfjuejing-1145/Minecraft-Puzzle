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
package net.minecraftforge.items.wrapper;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Forge 1.21.1 {@code net.minecraftforge.items.wrapper.InvWrapper}: a mutable
 * {@link net.minecraftforge.items.IItemHandler} view over a vanilla {@link Container}.
 *
 * <p>Insert/extract follow Forge's slot-filled-first semantics: {@link #insertItem} tops up the
 * existing stack in the slot (only when the two stacks can stack), respects the slot limit and the
 * incoming stack's own max size, and reports the remainder; {@link #extractItem} removes up to
 * {@code amount} (capped at the slot stack's max size) and reports the extracted stack. Both honour
 * {@code simulate}. Mutating calls mark the container changed.</p>
 *
 * <p>NBT round-trip: every non-empty slot is persisted under {@code Items} with its {@code Slot} and
 * {@code Stack}; deserialization clears the previous contents first so slots absent from the tag
 * come back empty.</p>
 */
public class InvWrapper implements IItemHandlerModifiable, INBTSerializable<CompoundTag> {

    private final Container inv;

    public InvWrapper(Container inv) {
        this.inv = inv;
    }

    public Container getInv() {
        return inv;
    }

    @Override
    public boolean equals(Object o) {
        if (o == this) {
            return true;
        }
        if (o == null || o.getClass() != getClass()) {
            return false;
        }
        return ((InvWrapper) o).inv == inv;
    }

    @Override
    public int hashCode() {
        return inv.hashCode();
    }

    @Override
    public int getSlots() {
        return inv.getContainerSize();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        validateSlotIndex(slot);
        return inv.getItem(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        validateSlotIndex(slot);
        if (stack.getCount() > getSlotLimit(slot)) {
            throw new RuntimeException("Stack " + stack + " exceeds slot limit " + getSlotLimit(slot));
        }
        inv.setItem(slot, stack);
        inv.setChanged();
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        validateSlotIndex(slot);
        ItemStack existing = inv.getItem(slot);
        int limit = getStackLimit(slot, stack);
        if (!existing.isEmpty()) {
            if (!ItemHandlerHelper.canItemStacksStack(stack, existing)) {
                return stack;
            }
            limit -= existing.getCount();
        }
        if (limit <= 0) {
            return stack;
        }
        boolean reachedLimit = stack.getCount() > limit;
        if (!simulate) {
            if (existing.isEmpty()) {
                inv.setItem(slot, reachedLimit ? ItemHandlerHelper.copyStackWithSize(stack, limit) : stack);
            } else {
                existing.grow(reachedLimit ? limit : stack.getCount());
            }
            inv.setChanged();
        }
        return reachedLimit ? ItemHandlerHelper.copyStackWithSize(stack, stack.getCount() - limit) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        validateSlotIndex(slot);
        ItemStack existing = inv.getItem(slot);
        if (existing.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int toExtract = Math.min(amount, existing.getMaxStackSize());
        if (existing.getCount() <= toExtract) {
            if (!simulate) {
                inv.setItem(slot, ItemStack.EMPTY);
                inv.setChanged();
                return existing;
            }
            return existing.copy();
        }
        if (!simulate) {
            inv.setItem(slot, ItemHandlerHelper.copyStackWithSize(existing, existing.getCount() - toExtract));
            inv.setChanged();
        }
        return ItemHandlerHelper.copyStackWithSize(existing, toExtract);
    }

    @Override
    public int getSlotLimit(int slot) {
        return Math.min(64, inv.getMaxStackSize());
    }

    protected int getStackLimit(int slot, ItemStack stack) {
        return Math.min(getSlotLimit(slot), stack.getMaxStackSize());
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return inv.canPlaceItem(slot, stack);
    }

    protected int validateSlotIndex(int slot) {
        if (slot < 0 || slot >= getSlots()) {
            throw new RuntimeException("Slot " + slot + " not in valid range - [0," + getSlots() + ")");
        }
        return slot;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider registries) {
        CompoundTag root = new CompoundTag();
        ListTag items = new ListTag();
        for (int slot = 0; slot < getSlots(); slot++) {
            ItemStack stack = getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", slot);
            entry.put("Stack", stack.save(registries, new CompoundTag()));
            items.add(entry);
        }
        root.put("Items", items);
        return root;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        if (tag == null) {
            return;
        }
        // The saved list is the authoritative snapshot: clear slots first so slots absent from the
        // tag come back empty (matches the vanilla ContainerHelper load semantics).
        for (int slot = 0; slot < getSlots(); slot++) {
            inv.setItem(slot, ItemStack.EMPTY);
        }
        ListTag items = tag.getList("Items", CompoundTag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag entry = items.getCompound(i);
            int slot = entry.getInt("Slot");
            if (slot < 0 || slot >= getSlots()) {
                continue;
            }
            inv.setItem(slot, ItemStack.parseOptional(registries, entry.getCompound("Stack")));
        }
        inv.setChanged();
    }
}