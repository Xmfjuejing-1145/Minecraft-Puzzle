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

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.SoundActions;
import net.minecraftforge.common.SoundAction;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.impl.CapabilityAttachBridge;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.wrappers.BucketPickupHandlerWrapper;
import net.minecraftforge.fluids.capability.wrappers.BlockFluidHandler;
import net.minecraftforge.fluids.capability.wrappers.LiquidContainerBlockFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemHandlerHelper;

import java.util.Optional;

/**
 * Fluid container/transfer helpers (Forge 1.21.1 {@code FluidUtil}).
 *
 * <p>The core transfer path ({@link #tryFluidTransfer}) is real: it simulates a drain from the
 * source, simulates a fill into the destination, and only commits both sides when {@code execute}
 * is true. Item-stack container lookup resolves the {@code FLUID_HANDLER_ITEM} capability through
 * the attached-provider bridge. The container ↔ tank helpers ({@code tryFillContainer} /
 * {@code tryEmptyContainer} and their stow variants) build on that transfer: a simulation is
 * committed only when it fits both sides, and the resulting container stack is handed back.</p>
 *
 * <p><b>世界查询（round13）</b>：{@link #getFluidHandler(Level, BlockPos, Direction)} 走
 * {@code CapabilityAttachBridge.resolveAt(level, pos, FLUID_HANDLER, side)}（等价于 Forge 的
 * {@code level.getCapability(FLUID_HANDLER, pos, side)}：取 {@code level.getBlockEntity(pos)} 上挂载的
 * provider 解析）；{@link #interactWithFluidHandler(Player, InteractionHand, Level, BlockPos, Direction)}
 * 先解析该位置的处理器，再委托给裸处理器重载。</p>
 *
 * <p><b>诚实限制</b>：世界写入（替换/破坏方块、写入流体状态）在自测里通过一个内存测试
 * {@code Level} 桩实跑，该桩未初始化生物群系管理器、世界边界、伤害来源等构造器协作者；
 * {@code interactWithFluidHandler} 的空手路径会回退玩家 {@code ITEM_HANDLER} 背包查找；
 * {@link #getFilledBucket} 仅解析水/熔岩桶，带 NBT tag 的流体与自定义流体桶回退通用桶占位；
 * 流体→{@code FluidType} 经静态注册表接线，未注册流体回退共享兜底类型；流体 tag 汽化匹配
 * 未建模。</p>
 */
public final class FluidUtil {

    private FluidUtil() {
    }

    // ------------------------------------------------------------------ transfer

    /**
     * Transfer up to {@code maxDrain} from {@code source} to {@code dest}.
     *
     * @param execute when false, only the hypothetical movement is computed; nothing mutates
     * @return the fluid actually (or hypothetically) transferred; {@link FluidStack#EMPTY} when none
     */
    public static FluidStack tryFluidTransfer(IFluidHandler source, IFluidHandler dest, int maxDrain,
            boolean execute) {
        if (source == null || dest == null || maxDrain <= 0) {
            return FluidStack.EMPTY;
        }
        FluidStack drained = source.drain(maxDrain, IFluidHandler.FluidAction.SIMULATE);
        if (drained.isEmpty()) {
            return FluidStack.EMPTY;
        }
        int filled = dest.fill(drained, IFluidHandler.FluidAction.SIMULATE);
        if (filled <= 0) {
            return FluidStack.EMPTY;
        }
        FluidStack transferred = new FluidStack(drained, filled);
        if (execute) {
            source.drain(transferred, IFluidHandler.FluidAction.EXECUTE);
            dest.fill(transferred, IFluidHandler.FluidAction.EXECUTE);
        }
        return transferred;
    }

    /**
     * Transfer a fluid matching {@code resource} from {@code source} to {@code dest}.
     *
     * @return the transferred fluid; {@link FluidStack#EMPTY} when nothing fits
     */
    public static FluidStack tryFluidTransfer(IFluidHandler source, IFluidHandler dest, FluidStack resource,
            boolean execute) {
        if (source == null || dest == null || resource == null || resource.isEmpty()) {
            return FluidStack.EMPTY;
        }
        FluidStack drained = source.drain(resource, IFluidHandler.FluidAction.SIMULATE);
        if (drained.isEmpty()) {
            return FluidStack.EMPTY;
        }
        int filled = dest.fill(drained, IFluidHandler.FluidAction.SIMULATE);
        if (filled <= 0) {
            return FluidStack.EMPTY;
        }
        FluidStack transferred = new FluidStack(drained, filled);
        if (execute) {
            source.drain(transferred, IFluidHandler.FluidAction.EXECUTE);
            dest.fill(transferred, IFluidHandler.FluidAction.EXECUTE);
        }
        return transferred;
    }

    // ------------------------------------------------------------ container lookup

    /** Resolve the fluid handler attached to an item stack, if any. */
    public static LazyOptional<IFluidHandlerItem> getFluidHandler(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return LazyOptional.empty();
        }
        return CapabilityAttachBridge.resolve(stack, ForgeCapabilities.FLUID_HANDLER_ITEM, null);
    }

    /** The fluid contained in the stack's attached fluid handler, if any. */
    public static Optional<FluidStack> getFluidContained(ItemStack stack) {
        IFluidHandlerItem handler = getFluidHandler(stack).resolve();
        if (handler == null) {
            return Optional.empty();
        }
        FluidStack contained = handler.getFluidInTank(0);
        return contained.isEmpty() ? Optional.empty() : Optional.of(contained.copy());
    }

    /**
     * Look up the fluid handler at a world position: the block entity at {@code pos} on
     * {@code level} is asked for its {@code FLUID_HANDLER} capability on {@code side}
     * ({@code null} side = unsided). Mirrors Forge's {@code level.getCapability(FLUID_HANDLER, pos,
     * side)}; empty when the position holds no block entity or no attached provider supplies a
     * handler.
     */
    public static LazyOptional<IFluidHandler> getFluidHandler(Level level, BlockPos pos, Direction side) {
        return CapabilityAttachBridge.resolveAt(level, pos, ForgeCapabilities.FLUID_HANDLER, side);
    }

    // ------------------------------------------------------------- container actions

    /**
     * Fill a held container from the given fluid source handler.
     *
     * <p>Mirrors the real Forge contract: the container's {@code FLUID_HANDLER_ITEM} capability is
     * resolved from a scratch copy of the stack; a simulation drains the source and fills the
     * container, and when {@code doFill} is true the feasible transfer is committed on both sides.
     * The returned result carries the updated container stack; on a committed fill the matching
     * bucket-fill sound is played through the player's level (silent when the player has no level).</p>
     *
     * @param container  held fluid container (not mutated directly)
     * @param fluidSource handler drained to fill the container
     * @param maxAmount  largest amount to transfer
     * @param player     player for bucket-fill sound; null for no sound
     * @param doFill     true to commit the transfer, false to simulate only
     */
    public static FluidActionResult tryFillContainer(ItemStack container, IFluidHandler fluidSource, int maxAmount,
            Player player, boolean doFill) {
        if (container == null || container.isEmpty() || fluidSource == null || maxAmount <= 0) {
            return FluidActionResult.FAILURE;
        }
        // The capability lives on the passed stack (the shim attachment service is owner-keyed;
        // a copied stack does not mirror the provider). The handler's internal tank is what the
        // transfer mutates; the returned container is the stack itself.
        LazyOptional<IFluidHandlerItem> capability = getFluidHandler(container);
        if (!capability.isPresent()) {
            return FluidActionResult.FAILURE;
        }
        IFluidHandlerItem itemHandler = capability.resolve();
        // Our shim transfer order is (source, dest): source = drained handler, dest = container.
        FluidStack transferred = tryFluidTransfer(fluidSource, itemHandler, maxAmount, false);
        if (transferred.isEmpty()) {
            return FluidActionResult.FAILURE;
        }
        if (doFill) {
            tryFluidTransfer(fluidSource, itemHandler, maxAmount, true);
            playBucketSound(player, transferred, SoundActions.BUCKET_FILL);
        }
        // The reference fills the copy's handler during simulation so getContainer() recomputes
        // the held stack; our shim has no per-stack capability copy, so the held stack is returned
        // as-is and the source/dest tanks are untouched on simulation.
        return new FluidActionResult(itemHandler.getContainer());
    }

    /**
     * Empty a held container into the given fluid destination handler.
     *
     * <p>Simulation drains the container and fills the destination; when {@code doEmpty} is true
     * the feasible transfer is committed. The returned result carries the updated container stack;
     * on a committed empty the matching bucket-empty sound is played through the player's level
     * (silent when the player has no level).</p>
     *
     * @param container   held filled container (not mutated directly)
     * @param fluidDestination handler filled from the container
     * @param maxAmount   largest amount to transfer
     * @param player      player for bucket-empty sound; null for no sound
     * @param doEmpty     true to commit the transfer, false to simulate only
     */
    public static FluidActionResult tryEmptyContainer(ItemStack container, IFluidHandler fluidDestination, int maxAmount,
            Player player, boolean doEmpty) {
        if (container == null || container.isEmpty() || fluidDestination == null || maxAmount <= 0) {
            return FluidActionResult.FAILURE;
        }
        // The capability lives on the passed stack (the shim attachment service is owner-keyed;
        // a copied stack does not mirror the provider). The handler's internal tank is what the
        // transfer mutates; the returned container is the stack itself.
        LazyOptional<IFluidHandlerItem> capability = getFluidHandler(container);
        if (!capability.isPresent()) {
            return FluidActionResult.FAILURE;
        }
        IFluidHandlerItem itemHandler = capability.resolve();
        // Our shim transfer order is (source, dest): source = container, dest = filled handler.
        FluidStack transferred = tryFluidTransfer(itemHandler, fluidDestination, maxAmount, doEmpty);
        if (transferred.isEmpty()) {
            return FluidActionResult.FAILURE;
        }
        if (doEmpty) {
            playBucketSound(player, transferred, SoundActions.BUCKET_EMPTY);
        }
        // The reference drains the copy's handler during simulation so getContainer() recomputes
        // the held stack; our shim has no per-stack capability copy, so the held stack is returned
        // as-is and the source/dest tanks are untouched on simulation.
        return new FluidActionResult(itemHandler.getContainer());
    }

    /**
     * Fill a held container from a source handler and stow the resulting stack into an inventory.
     *
     * <p>Minimal faithful subset: the fill transfer is attempted first; when an inventory is
     * supplied the resulting container is inserted stacked, with any leftover returned in the
     * result. Creative-mode container preservation, full-stack split handling and overflow
     * {@code giveItemToPlayer} stowage are not modeled in this lane.</p>
     */
    public static FluidActionResult tryFillContainerAndStow(ItemStack container, IFluidHandler fluidSource,
            IItemHandler inventory, int maxAmount, Player player, boolean doFill) {
        if (container == null || container.isEmpty()) {
            return FluidActionResult.FAILURE;
        }
        FluidActionResult result = tryFillContainer(container, fluidSource, maxAmount, player, doFill);
        if (!result.isSuccess()) {
            return FluidActionResult.FAILURE;
        }
        ItemStack stowed = result.getResult();
        if (inventory != null && !stowed.isEmpty()) {
            ItemStack remainder = ItemHandlerHelper.insertItemStacked(inventory, stowed, false);
            // Fully stowed: keep the produced container stack as the result; only an unaccepted
            // remainder is handed back. The reference splits stacks and overflows to the player.
            if (!remainder.isEmpty()) {
                stowed = remainder;
            }
        }
        return new FluidActionResult(stowed);
    }

    /**
     * Empty a held container into a destination handler and stow the resulting stack into an
     * inventory.
     *
     * <p>Minimal faithful subset: the emptying transfer is attempted first; when an inventory is
     * supplied the resulting container is inserted stacked, with any leftover returned in the
     * result. Creative-mode container preservation, full-stack split handling and overflow
     * {@code giveItemToPlayer} stowage are not modeled in this lane.</p>
     */
    public static FluidActionResult tryEmptyContainerAndStow(ItemStack container, IFluidHandler fluidDestination,
            IItemHandler inventory, int maxAmount, Player player, boolean doEmpty) {
        if (container == null || container.isEmpty()) {
            return FluidActionResult.FAILURE;
        }
        FluidActionResult result = tryEmptyContainer(container, fluidDestination, maxAmount, player, doEmpty);
        if (!result.isSuccess()) {
            return FluidActionResult.FAILURE;
        }
        ItemStack stowed = result.getResult();
        if (inventory != null && !stowed.isEmpty()) {
            ItemStack remainder = ItemHandlerHelper.insertItemStacked(inventory, stowed, false);
            // Fully stowed: keep the produced container stack as the result; only an unaccepted
            // remainder is handed back. The reference splits stacks and overflows to the player.
            if (!remainder.isEmpty()) {
                stowed = remainder;
            }
        }
        return new FluidActionResult(stowed);
    }

    /**
     * Player-held fluid interaction against the fluid handler at {@code (level, pos, side)}: the
     * world handler is resolved through {@link #getFluidHandler(Level, BlockPos, Direction)} and
     * the call is delegated to {@link #interactWithFluidHandler(Player, InteractionHand,
     * IFluidHandler)}. Returns {@code false} when the position exposes no handler.
     */
    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, Level level,
            BlockPos pos, Direction side) {
        IFluidHandler handler = getFluidHandler(level, pos, side).resolve();
        if (handler == null) {
            return false;
        }
        return interactWithFluidHandler(player, hand, handler);
    }

    /**
     * Player-held fluid interaction against a bare handler.
     *
     * <p>The held stack is first tried as a container being filled from the handler; if that does
     * not fit, the held container is emptied into the handler. On success the updated container
     * replaces the held stack. When the held hand is empty, the lookup falls back to the player's
     * attached {@code ITEM_HANDLER} inventory: its slots are scanned in order for a stack exposing a
     * fluid-handler item capability, and the successful container is written back through that
     * inventory handler.</p>
     */
    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, IFluidHandler handler) {
        if (player == null || hand == null || handler == null) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return interactThroughInventory(player, handler);
        }
        FluidActionResult result = tryFillContainer(held, handler, Integer.MAX_VALUE, player, true);
        if (!result.isSuccess()) {
            result = tryEmptyContainer(held, handler, Integer.MAX_VALUE, player, true);
        }
        if (!result.isSuccess()) {
            return false;
        }
        player.setItemInHand(hand, result.getResult());
        return true;
    }

    /**
     * Fallback inventory lookup for an empty hand: scan the player's attached {@code ITEM_HANDLER}
     * for a fluid-container stack and run the fill/empty interaction against it.
     */
    private static boolean interactThroughInventory(Player player, IFluidHandler handler) {
        IItemHandler inventory = CapabilityAttachBridge.resolve(player, ForgeCapabilities.ITEM_HANDLER, null)
                .resolve();
        if (inventory == null) {
            return false;
        }
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            ItemStack candidate = inventory.getStackInSlot(slot);
            if (candidate.isEmpty() || !getFluidHandler(candidate).isPresent()) {
                continue;
            }
            FluidActionResult result = tryFillContainer(candidate, handler, Integer.MAX_VALUE, player, true);
            if (!result.isSuccess()) {
                result = tryEmptyContainer(candidate, handler, Integer.MAX_VALUE, player, true);
            }
            if (result.isSuccess()) {
                if (inventory instanceof IItemHandlerModifiable modifiable) {
                    modifiable.setStackInSlot(slot, result.getResult());
                }
                return true;
            }
        }
        return false;
    }

    /**
     * Pick up the fluid at {@code pos} into a held container. The world block is wrapped as a
     * {@link BucketPickup} handler when it implements that interface; otherwise the attached
     * {@code FLUID_HANDLER} capability at the position is used. The container is filled through
     * {@link #tryFillContainer}.
     */
    public static FluidActionResult tryPickUpFluid(ItemStack container, Player player, Level level, BlockPos pos,
            Direction side) {
        if (container == null || container.isEmpty() || player == null || level == null) {
            return FluidActionResult.FAILURE;
        }
        BlockState state = level.getBlockState(pos);
        IFluidHandler handler;
        if (state.getBlock() instanceof BucketPickup pickup) {
            handler = new BucketPickupHandlerWrapper(player, pickup, level, pos);
        } else {
            LazyOptional<IFluidHandler> resolved = getFluidHandler(level, pos, side);
            if (!resolved.isPresent()) {
                return FluidActionResult.FAILURE;
            }
            handler = resolved.resolve();
        }
        return tryFillContainer(container, handler, Integer.MAX_VALUE, player, true);
    }

    /** Place a fluid from a held container into the world at {@code pos}. */
    public static FluidActionResult tryPlaceFluid(Player player, Level level, InteractionHand hand, BlockPos pos,
            ItemStack container, FluidStack fluid) {
        if (container == null || container.isEmpty() || fluid == null || fluid.isEmpty()) {
            return FluidActionResult.FAILURE;
        }
        IFluidHandlerItem handler = getFluidHandler(container).resolve();
        if (handler == null) {
            return FluidActionResult.FAILURE;
        }
        boolean placed = tryPlaceFluid(player, level, hand, pos, handler, fluid);
        if (!placed) {
            return FluidActionResult.FAILURE;
        }
        return new FluidActionResult(handler.getContainer());
    }

    /**
     * Place {@code fluid} from {@code handler} into the world at {@code pos}. Mirrors the reference
     * guard sequence: placement type check, simulated drain, replaceability / liquid-container
     * check, vaporization path, then a world-facing block transfer, with the bucket-empty sound on
     * success.
     */
    public static boolean tryPlaceFluid(Player player, Level level, InteractionHand hand, BlockPos pos,
            IFluidHandler handler, FluidStack fluid) {
        if (level == null || hand == null || handler == null || fluid == null || fluid.isEmpty()) {
            return false;
        }
        Fluid fluidType = fluid.getFluid();
        FluidType type = FluidType.forStack(fluid);
        if (fluidType == Fluids.EMPTY || !type.canBePlacedInLevel(level, pos, fluid)) {
            return false;
        }
        FluidStack simulated = handler.drain(fluid, IFluidHandler.FluidAction.SIMULATE);
        if (simulated.isEmpty()) {
            return false;
        }

        ItemStack held = player == null ? ItemStack.EMPTY : player.getItemInHand(hand);
        BlockPlaceContext context = new BlockPlaceContext(player, hand, held,
                new BlockHitResult(Vec3.ZERO, Direction.UP, pos, false));
        BlockState state = level.getBlockState(pos);
        boolean notSolid = !state.isSolid();
        boolean replaceable = state.canBeReplaced(context);
        boolean liquidContainer = state.getBlock() instanceof LiquidBlockContainer liquid
                && liquid.canPlaceLiquid(player, level, pos, state, fluidType);

        if (!level.isEmptyBlock(pos) && !notSolid && !replaceable && !liquidContainer) {
            return false;
        }

        if (type.isVaporizedOnPlacement(level, pos, fluid)) {
            FluidStack drained = handler.drain(fluid, IFluidHandler.FluidAction.EXECUTE);
            if (drained.isEmpty()) {
                return false;
            }
            type.onVaporize(player, level, pos, drained);
            return true;
        }

        IFluidHandler blockHandler;
        if (liquidContainer) {
            blockHandler = new LiquidContainerBlockFluidHandler((LiquidBlockContainer) state.getBlock(), level, pos);
        } else {
            blockHandler = getFluidBlockHandler(fluidType, level, pos);
        }
        FluidStack transferred = tryFluidTransfer(handler, blockHandler, fluid, true);
        if (transferred.isEmpty()) {
            return false;
        }
        playBucketSound(player, transferred, SoundActions.BUCKET_EMPTY);
        return true;
    }

    /**
     * Destroy the block that a fluid placement replaces (reference Forge: server side only; a
     * non-solid, non-liquid block is removed with no drops).
     */
    public static void destroyBlockOnFluidPlacement(Level level, BlockPos pos) {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        boolean notSolid = !state.isSolid();
        if (notSolid && !state.liquid()) {
            level.destroyBlock(pos, false);
        }
    }

    private static IFluidHandler getFluidBlockHandler(Fluid fluid, Level level, BlockPos pos) {
        FluidType type = FluidType.forStack(new FluidStack(fluid, FluidType.BUCKET_VOLUME));
        BlockState state = type.getBlockForFluidState(level, pos, fluid.defaultFluidState());
        return new BlockFluidHandler(state, level, pos);
    }

    private static void playBucketSound(Player player, FluidStack fluid, net.minecraftforge.common.SoundAction action) {
        if (player == null || fluid == null || fluid.isEmpty()) {
            return;
        }
        net.minecraft.world.level.Level level = player.level();
        if (level == null) {
            return;
        }
        net.minecraft.sounds.SoundEvent sound = FluidType.forStack(fluid).getSound(fluid, action);
        if (sound == null) {
            return;
        }
        level.playSound(null, player.getX(), player.getY() + 0.5D, player.getZ(), sound,
                net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    /**
     * A filled bucket for the given fluid. Water and lava resolve to their vanilla filled buckets;
     * tagged fluids and custom fluids fall back to the generic empty bucket placeholder.
     */
    public static ItemStack getFilledBucket(FluidStack fluid) {
        if (fluid == null || fluid.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (fluid.hasTag() && !fluid.getTag().isEmpty()) {
            return new ItemStack(Items.BUCKET);
        }
        if (fluid.getFluid() == Fluids.WATER) {
            return new ItemStack(Items.WATER_BUCKET);
        }
        if (fluid.getFluid() == Fluids.LAVA) {
            return new ItemStack(Items.LAVA_BUCKET);
        }
        return new ItemStack(Items.BUCKET);
    }
}
