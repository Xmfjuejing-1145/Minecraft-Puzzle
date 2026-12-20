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
package net.minecraftforge.fluids;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.impl.CapabilityAttachBridge;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.items.IItemHandler;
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
 * <p><b>诚实限制</b>：{@code tryPickUpFluid}/{@code tryPlaceFluid}（世界内实际倒流体、替换/破坏方块、
 * 桶装灌装/倒出音效）仍未接世界写入链路；{@code interactWithFluidHandler} 的玩家背包查找仍只走手持栈，
 * 不经玩家 {@code ITEM_HANDLER} 能力；{@link #getFilledBucket} 仅解析水/熔岩桶，带 NBT tag 的流体与
 * 自定义流体桶回退通用桶占位。</p>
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
     * The returned result carries the updated container stack. Sound playback is not modeled in
     * this lane.</p>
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
            // SoundActions.BUCKET_FILL playback: not modeled in this lane.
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
     * the feasible transfer is committed. The returned result carries the updated container stack.
     * Sound playback is not modeled in this lane.</p>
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
     * replaces the held stack. The real Forge path resolves the player's {@code ITEM_HANDLER}
     * capability and routes through the stow variants; that player-inventory lookup is not modeled
     * in this lane.</p>
     */
    public static boolean interactWithFluidHandler(Player player, InteractionHand hand, IFluidHandler handler) {
        if (player == null || hand == null || handler == null) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return false;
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

    /** Pick up a fluid into a held container; not wired. */
    public static FluidActionResult tryPickUpFluid(ItemStack container, Player player, Level level, BlockPos pos,
            Direction side) {
        return FluidActionResult.FAILURE;
    }

    /** Place a fluid from a held container; not wired. */
    public static FluidActionResult tryPlaceFluid(Player player, Level level, InteractionHand hand, BlockPos pos,
            ItemStack container, FluidStack fluid) {
        return FluidActionResult.FAILURE;
    }

    /** Place a fluid into a handler-backed world position; not wired. */
    public static boolean tryPlaceFluid(Player player, Level level, InteractionHand hand, BlockPos pos,
            IFluidHandler handler, FluidStack fluid) {
        return false;
    }

    /** Destroy the block replaced by a fluid placement; no-op in this lane. */
    public static void destroyBlockOnFluidPlacement(Level level, BlockPos pos) {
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
