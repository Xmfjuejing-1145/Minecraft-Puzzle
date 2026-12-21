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
package net.minecraftforge.fluids.capability.wrappers;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.lang.reflect.Field;

/**
 * Fluid handler wrapping a {@link BucketPickup} block (Forge 1.21.1 {@code
 * BucketPickupHandlerWrapper}). Draining invokes {@code pickupBlock} and maps the resulting filled
 * bucket back to its fluid; filling is not supported by the world side.
 */
public class BucketPickupHandlerWrapper implements IFluidHandler {

    private static Field CONTENT_FIELD;

    protected final Player player;
    protected final BucketPickup bucketPickupHandler;
    protected final Level world;
    protected final BlockPos blockPos;

    public BucketPickupHandlerWrapper(Player player, BucketPickup bucketPickupHandler, Level world, BlockPos blockPos) {
        this.player = player;
        this.bucketPickupHandler = bucketPickupHandler;
        this.world = world;
        this.blockPos = blockPos;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        FluidState state = world.getFluidState(blockPos);
        if (state.isEmpty()) {
            return FluidStack.EMPTY;
        }
        return new FluidStack(state.getType(), FluidType.BUCKET_VOLUME);
    }

    @Override
    public int getTankCapacity(int tank) {
        return FluidType.BUCKET_VOLUME;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        return true;
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return 0;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        if (resource == null || resource.isEmpty() || resource.getAmount() > FluidType.BUCKET_VOLUME) {
            return FluidStack.EMPTY;
        }
        FluidState state = world.getFluidState(blockPos);
        if (state.isEmpty()) {
            return FluidStack.EMPTY;
        }
        Fluid fluid = state.getType();
        if (resource.getFluid() != fluid) {
            return FluidStack.EMPTY;
        }
        if (!action.execute()) {
            return new FluidStack(fluid, FluidType.BUCKET_VOLUME);
        }
        ItemStack picked = bucketPickupHandler.pickupBlock(player, world, blockPos, world.getBlockState(blockPos));
        if (picked == null || picked.isEmpty() || !(picked.getItem() instanceof BucketItem bucket)) {
            return FluidStack.EMPTY;
        }
        Fluid content = readBucketContent(bucket);
        if (content == null || content != fluid) {
            return FluidStack.EMPTY;
        }
        return new FluidStack(content, FluidType.BUCKET_VOLUME);
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        if (maxDrain > FluidType.BUCKET_VOLUME) {
            return FluidStack.EMPTY;
        }
        FluidState state = world.getFluidState(blockPos);
        if (state.isEmpty()) {
            return FluidStack.EMPTY;
        }
        Fluid fluid = state.getType();
        if (!action.execute()) {
            return new FluidStack(fluid, FluidType.BUCKET_VOLUME);
        }
        ItemStack picked = bucketPickupHandler.pickupBlock(player, world, blockPos, world.getBlockState(blockPos));
        if (picked == null || picked.isEmpty() || !(picked.getItem() instanceof BucketItem bucket)) {
            return FluidStack.EMPTY;
        }
        Fluid content = readBucketContent(bucket);
        if (content == null) {
            return FluidStack.EMPTY;
        }
        return new FluidStack(content, FluidType.BUCKET_VOLUME);
    }

    /**
     * Reflectively read the {@code content} fluid of a real {@link BucketItem} (Forge: the
     * vanilla bucket already exposes the fluid through this field). The plain empty bucket
     * ({@code Items.BUCKET}) is a {@link BucketItem} whose content is {@code Fluids.EMPTY};
     * non-{@link BucketItem} items resolve to {@code null}. Public so the self-test can drive
     * the reflection against real bucket items.
     */
    public static Fluid readBucketContent(net.minecraft.world.item.Item bucket) {
        if (!(bucket instanceof BucketItem bucketItem)) {
            return null;
        }
        try {
            if (CONTENT_FIELD == null) {
                CONTENT_FIELD = BucketItem.class.getDeclaredField("content");
                CONTENT_FIELD.setAccessible(true);
            }
            Object value = CONTENT_FIELD.get(bucketItem);
            return value instanceof Fluid fluid ? fluid : null;
        } catch (ReflectiveOperationException failure) {
            return null;
        }
    }
}
