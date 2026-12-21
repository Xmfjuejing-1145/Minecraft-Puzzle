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
package net.minecraftforge.fluids;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Objects;

/**
 * A stack of a {@link Fluid} with an amount and an optional NBT tag (Forge 1.21.1 shape,
 * {@code net.minecraftforge.fluids.FluidStack}).
 *
 * <p>Semantics mirrored from the real Forge 52.x class: equality is fluid identity + amount +
 * tag; {@link #isFluidEqual(FluidStack)} compares fluid and tag but not amount; {@link #copy()}
 * deep-copies the tag; an empty stack (null/empty fluid or non-positive amount) normalizes to
 * {@link #EMPTY} on copy. The NBT wire format matches real Forge: {@code FluidName} (registry
 * key), {@code Amount} (int), optional {@code Tag} compound.</p>
 *
 * <p><b>诚实限制</b>：本类不承载 data-component 视图（NeoForge 路线在
 * {@code net.neoforged.neoforge.fluids.FluidStack} 上）；流体桶物品换算、客户端渲染属性未建模。</p>
 */
public final class FluidStack {

    /** Shared empty stack; never holds a fluid. */
    public static final FluidStack EMPTY = new FluidStack((Fluid) null, 0);

    private Fluid fluid;
    private int amount;
    private CompoundTag tag;

    public FluidStack(Fluid fluid, int amount) {
        this(fluid, amount, null);
    }

    public FluidStack(Fluid fluid, int amount, CompoundTag tag) {
        this.fluid = fluid;
        this.amount = amount;
        this.tag = tag == null || tag.isEmpty() ? null : tag;
        updateEmpty();
    }

    /** Copy constructor with a new amount; copies the source tag. */
    public FluidStack(FluidStack other, int amount) {
        this(other.fluid, amount, other.tag == null ? null : other.tag.copy());
    }

    /** Read a stack previously written by {@link #writeToNBT(CompoundTag)}. */
    public static FluidStack loadFluidStackFromNBT(CompoundTag nbt) {
        if (nbt == null || nbt.isEmpty()) {
            return EMPTY;
        }
        String name = nbt.getString("FluidName");
        if (name.isEmpty()) {
            return EMPTY;
        }
        ResourceLocation key = ResourceLocation.tryParse(name);
        Fluid fluid = key == null ? null : BuiltInRegistries.FLUID.get(key);
        if (fluid == null || fluid == Fluids.EMPTY) {
            return EMPTY;
        }
        int amount = nbt.getInt("Amount");
        CompoundTag tag = nbt.contains("Tag") ? nbt.getCompound("Tag") : null;
        return new FluidStack(fluid, amount, tag);
    }

    /** Write this stack into {@code prefix} (real Forge wire layout). */
    public CompoundTag writeToNBT(CompoundTag prefix) {
        if (isEmpty()) {
            return prefix;
        }
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(fluid);
        prefix.putString("FluidName", key.toString());
        prefix.putInt("Amount", amount);
        if (tag != null) {
            prefix.put("Tag", tag.copy());
        }
        return prefix;
    }

    /** Whether this stack carries no usable fluid. */
    public boolean isEmpty() {
        return fluid == null || fluid == Fluids.EMPTY || amount <= 0;
    }

    protected void updateEmpty() {
        if (fluid == Fluids.EMPTY || amount <= 0) {
            this.fluid = fluid == Fluids.EMPTY ? Fluids.EMPTY : fluid;
        }
    }

    /** The fluid, normalized to {@link Fluids#EMPTY} when this stack is empty. */
    public final Fluid getFluid() {
        return isEmpty() ? Fluids.EMPTY : fluid;
    }

    /** The raw fluid field, without empty normalization. */
    public final Fluid getRawFluid() {
        return fluid;
    }

    public int getAmount() {
        return amount;
    }

    public void setAmount(int amount) {
        this.amount = amount;
        updateEmpty();
    }

    public void grow(int amount) {
        this.amount += amount;
    }

    public void shrink(int amount) {
        this.amount -= amount;
    }

    public boolean hasTag() {
        return tag != null && !tag.isEmpty();
    }

    public CompoundTag getTag() {
        return tag;
    }

    public void setTag(CompoundTag tag) {
        this.tag = tag == null || tag.isEmpty() ? null : tag;
    }

    public CompoundTag getOrCreateTag() {
        if (tag == null) {
            tag = new CompoundTag();
        }
        return tag;
    }

    public CompoundTag getChildTag(String key) {
        return tag == null ? null : tag.getCompound(key);
    }

    public CompoundTag getOrCreateChildTag(String key) {
        CompoundTag child = getChildTag(key);
        if (child == null || child.isEmpty()) {
            child = new CompoundTag();
            getOrCreateTag().put(key, child);
        }
        return child;
    }

    public void removeChildTag(String key) {
        if (tag != null) {
            tag.remove(key);
        }
    }

    /** Deep copy; {@link #EMPTY} when this stack is empty. */
    public FluidStack copy() {
        if (isEmpty()) {
            return EMPTY;
        }
        return new FluidStack(fluid, amount, tag == null ? null : tag.copy());
    }

    /** Compare fluid identity and tag, ignoring amount. */
    public boolean isFluidEqual(FluidStack other) {
        if (other == null) {
            return false;
        }
        if (isEmpty() && other.isEmpty()) {
            return true;
        }
        return fluid == other.fluid && areFluidStackTagsEqual(this, other);
    }

    public static boolean areFluidStackTagsEqual(FluidStack a, FluidStack b) {
        if (a == null || b == null) {
            return a == b;
        }
        CompoundTag ta = a.hasTag() ? a.tag : null;
        CompoundTag tb = b.hasTag() ? b.tag : null;
        return Objects.equals(ta, tb);
    }

    /** Whether {@code this} contains at least the fluid and amount of {@code other}. */
    public boolean containsFluid(FluidStack other) {
        return other != null && isFluidEqual(other) && amount >= other.amount;
    }

    /** Compare fluid, tag and amount (exact match). */
    public boolean isFluidStackIdentical(FluidStack other) {
        return other != null && isFluidEqual(other) && amount == other.amount;
    }

    /** Whether the fluid contained in {@code stack} matches this stack's fluid and tag. */
    public boolean isFluidEqual(ItemStack stack) {
        return FluidUtil.getFluidContained(stack).map(this::isFluidEqual).orElse(false);
    }

    public Component getDisplayName() {
        return Component.translatable(getTranslationKey());
    }

    public String getTranslationKey() {
        if (isEmpty()) {
            return "fluid.puzzle.empty.name";
        }
        return BuiltInRegistries.FLUID.getKey(fluid).toLanguageKey() + ".name";
    }

    /** The {@link FluidType} associated with this fluid, resolved through the static registry. */
    public FluidType getFluidType() {
        return FluidType.forStack(this);
    }

    @Override
    public final boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof FluidStack other)) {
            return false;
        }
        return isFluidEqual(other) && amount == other.amount;
    }

    @Override
    public final int hashCode() {
        return Objects.hash(fluid, amount, tag);
    }

    @Override
    public String toString() {
        return isEmpty() ? "FluidStack{EMPTY}" : amount + " " + BuiltInRegistries.FLUID.getKey(fluid);
    }
}
