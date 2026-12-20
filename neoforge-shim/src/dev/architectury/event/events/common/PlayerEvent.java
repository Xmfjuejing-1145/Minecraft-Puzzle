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
package dev.architectury.event.events.common;

import dev.architectury.event.CompoundEventResult;
import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventResult;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.common.PlayerEvent} (all fields and
 * nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.EventHandler.init()}: {@code PLAYER_JOIN} ← Forge
 * {@code PlayerLoggedInEvent}, {@code PLAYER_QUIT} ← {@code PlayerLoggedOutEvent}; every other
 * field is additionally subscribed when the runtime exposes the matching Forge-family player event
 * class (the bridge uses a reflective subscription helper so it also works unchanged against the
 * real Forge 1.21.1 event names).</p>
 *
 * <p><b>诚实限制（round14-A）</b>：当前 forge-shim 的 {@code net.minecraftforge.event.entity.player.PlayerEvent}
 * 只含 {@code PlayerLoggedInEvent}/{@code PlayerLoggedOutEvent}，没有
 * {@code PlayerRespawnEvent}/{@code AdvancementEvent}/{@code PlayerCloneEvent}/{@code ItemCraftedEvent}/
 * {@code ItemSmeltedEvent}/{@code EntityItemPickupEvent}/{@code PlayerChangedDimensionEvent}/
 * {@code ItemTossEvent}/{@code PlayerContainerEvent}/{@code FillBucketEvent}/{@code AttackEntityEvent}。
 * 因此除 {@code PLAYER_JOIN}/{@code PLAYER_QUIT} 外的字段在本仓库的默认运行时里暂时没有自动
 * 触发器（类缺失时反射订阅安全跳过）；字段与接口本身已按 13.0.8 形状声明，mod 可正常引用/注册，
 * 也可通过 {@code invoker()} 主动发布。补齐 forge-shim 的 Forge PlayerEvent 事件族并接核心 post
 * 点后桥接会自动生效（记录残余）。</p>
 */
public interface PlayerEvent {

    Event<PlayerJoin> PLAYER_JOIN = EventFactory.createLoop(PlayerJoin.class);

    Event<PlayerQuit> PLAYER_QUIT = EventFactory.createLoop(PlayerQuit.class);

    Event<PlayerRespawn> PLAYER_RESPAWN = EventFactory.createLoop(PlayerRespawn.class);

    Event<PlayerAdvancement> PLAYER_ADVANCEMENT = EventFactory.createLoop(PlayerAdvancement.class);

    Event<PlayerClone> PLAYER_CLONE = EventFactory.createLoop(PlayerClone.class);

    Event<CraftItem> CRAFT_ITEM = EventFactory.createLoop(CraftItem.class);

    Event<SmeltItem> SMELT_ITEM = EventFactory.createLoop(SmeltItem.class);

    Event<PickupItemPredicate> PICKUP_ITEM_PRE = EventFactory.createEventResult(PickupItemPredicate.class);

    Event<PickupItem> PICKUP_ITEM_POST = EventFactory.createLoop(PickupItem.class);

    Event<ChangeDimension> CHANGE_DIMENSION = EventFactory.createLoop(ChangeDimension.class);

    Event<DropItem> DROP_ITEM = EventFactory.createEventResult(DropItem.class);

    Event<OpenMenu> OPEN_MENU = EventFactory.createLoop(OpenMenu.class);

    Event<CloseMenu> CLOSE_MENU = EventFactory.createLoop(CloseMenu.class);

    Event<FillBucket> FILL_BUCKET = EventFactory.createCompoundEventResult(FillBucket.class);

    Event<AttackEntity> ATTACK_ENTITY = EventFactory.createEventResult(AttackEntity.class);

    interface PlayerJoin {
        void join(ServerPlayer player);
    }

    interface PlayerQuit {
        void quit(ServerPlayer player);
    }

    interface PlayerRespawn {
        void respawn(ServerPlayer newPlayer, boolean conqueredEnd,
                     Entity.RemovalReason removalReason);
    }

    interface PlayerAdvancement {
        void award(ServerPlayer player, AdvancementHolder advancement);
    }

    interface PlayerClone {
        void clone(ServerPlayer oldPlayer, ServerPlayer newPlayer, boolean wonGame);
    }

    interface CraftItem {
        void craft(Player player, ItemStack crafted, Container craftMatrix);
    }

    interface SmeltItem {
        void smelt(Player player, ItemStack smelted);
    }

    interface PickupItemPredicate {
        EventResult canPickup(Player player, ItemEntity entity, ItemStack stack);
    }

    interface PickupItem {
        void pickup(Player player, ItemEntity entity, ItemStack stack);
    }

    interface ChangeDimension {
        void change(ServerPlayer player, ResourceKey<Level> oldLevel, ResourceKey<Level> newLevel);
    }

    interface DropItem {
        EventResult drop(Player player, ItemEntity entity);
    }

    interface OpenMenu {
        void open(Player player, AbstractContainerMenu menu);
    }

    interface CloseMenu {
        void close(Player player, AbstractContainerMenu menu);
    }

    interface FillBucket {
        CompoundEventResult<ItemStack> fill(Player player, Level level, ItemStack stack,
                                            HitResult target);
    }

    interface AttackEntity {
        EventResult attack(Player player, Level level, Entity target, InteractionHand hand,
                           EntityHitResult result);
    }
}