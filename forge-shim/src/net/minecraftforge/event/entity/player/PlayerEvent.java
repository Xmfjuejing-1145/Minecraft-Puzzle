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

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.Cancelable;

/** Base of Forge's player events (1.21.1 shape). */
public class PlayerEvent extends LivingEvent {

    public PlayerEvent(Player player) {
        super(player);
    }

    @Override
    public Player getEntity() {
        return (Player) super.getEntity();
    }

    /** Fired on the server once the player has fully joined (after the join packet). */
    public static class PlayerLoggedInEvent extends PlayerEvent {
        public PlayerLoggedInEvent(Player player) {
            super(player);
        }
    }

    /** Fired on the server when the player disconnects, before the entity is removed. */
    public static class PlayerLoggedOutEvent extends PlayerEvent {
        public PlayerLoggedOutEvent(Player player) {
            super(player);
        }
    }

    /** Fired after a player respawns (death / end-portal / dimension return). */
    public static class PlayerRespawnEvent extends PlayerEvent {

        private final boolean conqueredEnd;
        private final Entity.RemovalReason removalReason;

        public PlayerRespawnEvent(Player player, boolean conqueredEnd,
                                  Entity.RemovalReason removalReason) {
            super(player);
            this.conqueredEnd = conqueredEnd;
            this.removalReason = removalReason;
        }

        public boolean isConqueredEnd() {
            return conqueredEnd;
        }

        public Entity.RemovalReason getRemovalReason() {
            return removalReason;
        }
    }

    /** Fired when a player entity is cloned across death or dimension travel. */
    public static class Clone extends PlayerEvent {

        private final Player oldPlayer;
        private final boolean wonGame;

        public Clone(Player oldPlayer, Player newPlayer, boolean wonGame) {
            super(newPlayer);
            this.oldPlayer = oldPlayer;
            this.wonGame = wonGame;
        }

        public Player getOldPlayer() {
            return oldPlayer;
        }

        public boolean getWasDeath() {
            return wonGame;
        }
    }

    /** Fired when the player crafts an item on a crafting matrix. */
    public static class ItemCraftedEvent extends PlayerEvent {

        private final ItemStack crafted;
        private final Container craftMatrix;

        public ItemCraftedEvent(Player player, ItemStack crafted, Container craftMatrix) {
            super(player);
            this.crafted = crafted;
            this.craftMatrix = craftMatrix;
        }

        public ItemStack getCrafting() {
            return crafted;
        }

        public Container getCraftMatrix() {
            return craftMatrix;
        }
    }

    /** Fired when the player smelts an item through a furnace. */
    public static class ItemSmeltedEvent extends PlayerEvent {

        private final ItemStack smelted;

        public ItemSmeltedEvent(Player player, ItemStack smelted) {
            super(player);
            this.smelted = smelted;
        }

        public ItemStack getSmelting() {
            return smelted;
        }
    }

    /** Fired when the player changes dimension. */
    public static class PlayerChangedDimensionEvent extends PlayerEvent {

        private final ResourceKey<Level> from;
        private final ResourceKey<Level> to;

        public PlayerChangedDimensionEvent(Player player, ResourceKey<Level> from,
                                           ResourceKey<Level> to) {
            super(player);
            this.from = from;
            this.to = to;
        }

        public ResourceKey<Level> getFrom() {
            return from;
        }

        public ResourceKey<Level> getTo() {
            return to;
        }
    }

    /**
     * Fired when the player fills a bucket (1.21.1 shape). The Architectury bridge maps this to
     * {@code PlayerEvent.FILL_BUCKET} ({@code fill(player, level, stack, target)}).
     */
    public static class FillBucketEvent extends PlayerEvent {

        private final Level level;
        private final ItemStack stack;
        private final HitResult target;

        public FillBucketEvent(Player player, Level level, ItemStack stack, HitResult target) {
            super(player);
            this.level = level;
            this.stack = stack;
            this.target = target;
        }

        public Level getLevel() {
            return level;
        }

        public ItemStack getStack() {
            return stack;
        }

        public HitResult getTarget() {
            return target;
        }
    }

    /** Fired when the player attacks an entity (1.21.1 shape). */
    @Cancelable
    public static class AttackEntityEvent extends PlayerEvent {

        private final Entity target;
        private final InteractionHand hand;
        private final EntityHitResult hitResult;

        public AttackEntityEvent(Player player, Entity target, InteractionHand hand,
                                 EntityHitResult hitResult) {
            super(player);
            this.target = target;
            this.hand = hand;
            this.hitResult = hitResult;
        }

        public Entity getTarget() {
            return target;
        }

        public InteractionHand getHand() {
            return hand;
        }

        public EntityHitResult getHitResult() {
            return hitResult;
        }
    }
}
