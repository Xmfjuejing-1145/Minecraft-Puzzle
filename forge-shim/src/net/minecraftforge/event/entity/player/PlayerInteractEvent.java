/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.event.entity.player;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge player interaction events (1.21.1 shape).
 *
 * <p>Only the shapes a mod can subscribe to are declared here. {@code RightClickBlock} mirrors
 * Forge's tri-state {@code useBlock}/{@code useItem} contract; the bridge fires it (and honours
 * {@link #isCanceled()}) from the existing {@code ItemStack.use} patch.</p>
 */
public class PlayerInteractEvent extends PlayerEvent {

    private final InteractionHand hand;
    private final BlockPos pos;
    private final Direction face;
    private InteractionResult cancellationResult = InteractionResult.PASS;

    protected PlayerInteractEvent(Player player, InteractionHand hand, BlockPos pos, Direction face) {
        super(player);
        this.hand = hand;
        this.pos = pos;
        this.face = face;
    }

    public InteractionHand getHand() {
        return hand;
    }

    public BlockPos getPos() {
        return pos;
    }

    public Direction getFace() {
        return face;
    }

    public InteractionResult getCancellationResult() {
        return cancellationResult;
    }

    public void setCancellationResult(InteractionResult result) {
        this.cancellationResult = result;
    }

    /** Right click on a block; {@code useBlock}/{@code useItem} steer vanilla's follow-up calls. */
    @Cancelable
    public static class RightClickBlock extends PlayerInteractEvent {

        private Result useBlock = Result.DEFAULT;
        private Result useItem = Result.DEFAULT;
        private final BlockHitResult hitVec;

        public RightClickBlock(Player player, InteractionHand hand, BlockPos pos, BlockHitResult hitVec) {
            super(player, hand, pos, hitVec == null ? null : hitVec.getDirection());
            this.hitVec = hitVec;
        }

        public Result getUseBlock() {
            return useBlock;
        }

        public Result getUseItem() {
            return useItem;
        }

        public BlockHitResult getHitVec() {
            return hitVec;
        }

        public void setUseBlock(Result triggerBlock) {
            this.useBlock = triggerBlock;
        }

        public void setUseItem(Result triggerItem) {
            this.useItem = triggerItem;
        }

        @Override
        public void setCanceled(boolean canceled) {
            super.setCanceled(canceled);
            if (canceled) {
                useBlock = Result.DENY;
                useItem = Result.DENY;
            }
        }
    }

    /** Right click in the air / with no block target. */
    @Cancelable
    public static class RightClickItem extends PlayerInteractEvent {
        public RightClickItem(Player player, InteractionHand hand) {
            super(player, hand, player == null ? BlockPos.ZERO : player.blockPosition(), null);
        }
    }

    /** Left click on a block (client or server, depending on the vanilla call site). */
    @Cancelable
    public static class LeftClickBlock extends PlayerInteractEvent {

        private final BlockState state;
        private final Vec3 hitVec;

        public LeftClickBlock(Player player, BlockPos pos, Direction face, BlockState state, Vec3 hitVec) {
            super(player, InteractionHand.MAIN_HAND, pos, face);
            this.state = state;
            this.hitVec = hitVec;
        }

        public BlockState getState() {
            return state;
        }

        public Vec3 getHitVec() {
            return hitVec;
        }
    }

    /** Left click in the air. */
    @Cancelable
    public static class LeftClickEmpty extends PlayerInteractEvent {
        public LeftClickEmpty(Player player) {
            super(player, InteractionHand.MAIN_HAND, player == null ? BlockPos.ZERO : player.blockPosition(), null);
        }
    }

    /** Convenience for bridges: level is only used by callers that need to query the world. */
    protected static Level levelOf(Player player) {
        return player == null ? null : player.level();
    }
}