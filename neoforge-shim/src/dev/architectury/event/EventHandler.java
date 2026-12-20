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
package dev.architectury.event;

import dev.architectury.event.events.common.BlockEvent;
import dev.architectury.event.events.common.ChunkEvent;
import dev.architectury.event.events.common.ChatEvent;
import dev.architectury.event.events.common.CommandPerformEvent;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.event.events.common.ExplosionEvent;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.LightningEvent;
import dev.architectury.event.events.common.LootEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.event.forge.LootTableModificationContextImpl;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import dev.architectury.utils.value.IntValue;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.LootTableLoadEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent.LevelTickEvent;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.EntityEnterSectionEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityStruckByLightningEvent;
import net.minecraftforge.event.entity.living.AnimalTameEvent;
import net.minecraftforge.event.entity.living.FinalizeSpawnEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AdvancementEvent;
import net.minecraftforge.event.entity.player.ItemEntityPickupEvent;
import net.minecraftforge.event.entity.player.ItemTossEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.impl.ForgeLoaderSupport;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Architectury event handler bootstrap ({@code dev.architectury.event.EventHandler}, 13.0.8 shape,
 * round14-A expansion).
 *
 * <p>{@link #init()} is idempotent on the game bus side: the first call subscribes the common-event
 * bridge on the shared Forge-family game bus ({@code MinecraftForge.EVENT_BUS}) and the mod-bus
 * setup hook; later calls are no-ops except that they never double-subscribe.</p>
 *
 * <h2>Common event bridge (verified against {@code architectury-13.0.8-neoforge.jar} bytecode)</h2>
 * <ul>
 *   <li>{@code ServerAboutToStartEvent}/{@code ServerStartingEvent}/{@code ServerStartedEvent}/
 *       {@code ServerStoppingEvent}/{@code ServerStoppedEvent} → {@code LifecycleEvent.SERVER_*}</li>
 *   <li>{@code ServerTickEvent.Pre/Post} → {@code TickEvent.SERVER_PRE/POST}</li>
 *   <li>{@code LevelTickEvent.Pre/Post} for {@link ServerLevel} →
 *       {@code TickEvent.SERVER_LEVEL_PRE/POST}</li>
 *   <li>{@code PlayerTickEvent.Pre/Post} → {@code TickEvent.PLAYER_PRE/POST}</li>
 *   <li>{@code PlayerLoggedInEvent}/{@code PlayerLoggedOutEvent} ({@link ServerPlayer}) →
 *       {@code PlayerEvent.PLAYER_JOIN}/{@code PLAYER_QUIT}</li>
 *   <li>{@code RegisterCommandsEvent} → {@code CommandRegistrationEvent.EVENT}</li>
 *   <li>{@code BlockEvent.BreakEvent} (server player + {@link Level}) → {@code BlockEvent.BREAK}
 *       (an {@code IntValue} wraps {@code getExpToDrop}/{@code setExpToDrop}; interrupting-false
 *       cancels)</li>
 *   <li>{@code BlockEvent.EntityPlaceEvent} (covers {@code EntityMultiPlaceEvent} through the
 *       bus's hierarchy dispatch) → {@code BlockEvent.PLACE} (interrupting-false cancels)</li>
 *   <li>{@code LivingDeathEvent} → {@code EntityEvent.LIVING_DEATH} (interrupting-false cancels)</li>
 *   <li>{@code LivingHurtEvent} → {@code EntityEvent.LIVING_HURT} (interrupting-false cancels)</li>
 *   <li>{@code LootTableLoadEvent} → {@code LootEvent.MODIFY_LOOT_TABLE} (key from
 *       {@code Registries.LOOT_TABLE}, {@link LootTableModificationContextImpl}, {@code builtin=true})</li>
 *   <li>{@code PlayerInteractEvent.RightClickItem} → {@code InteractionEvent.RIGHT_CLICK_ITEM}
 *       (present compound result: cancel + {@code setCancellationResult(result.asMinecraft())})</li>
 *   <li>{@code PlayerInteractEvent.RightClickBlock} → {@code InteractionEvent.RIGHT_CLICK_BLOCK}
 *       (present result: cancel + cancellation result + {@code useBlock/useItem = DENY}, the
 *       Forge-side equivalent of NeoForge's {@code TriState.FALSE})</li>
 *   <li>{@code PlayerInteractEvent.LeftClickBlock} with action {@code START} only →
 *       {@code InteractionEvent.LEFT_CLICK_BLOCK} (present result: cancel + {@code useBlock/useItem}
 *       = {@code ALLOW} when the result value is {@code true}, otherwise {@code DENY}; mirrors
 *       {@code TriState.TRUE/FALSE})</li>
 *   <li>{@code PlayerInteractEvent.EntityInteract} → {@code InteractionEvent.INTERACT_ENTITY}
 *       (present result: cancel + cancellation result)</li>
 * </ul>
 *
 * <h2>Lifecycle</h2>
 * <ul>
 *   <li>{@code LifecycleEvent.SETUP} ← Forge mod-bus {@code FMLCommonSetupEvent}: subscribed on the
 *       active {@link ModContainer}'s event bus (when bound) and on every bus returned by
 *       {@link ForgeLoaderSupport#allEventBuses()} at {@link #init()} time; additional mod buses can
 *       be attached later through {@link #subscribeModBus(IEventBus)} (idempotent per bus).</li>
 *   <li>{@code LifecycleEvent.SERVER_LEVEL_LOAD/UNLOAD/SAVE} ← {@code net.minecraftforge.event.level.LevelEvent.Load/Unload/Save}
 *       subscribed reflectively when those event classes exist on the runtime classpath (see the
 *       honesty note).</li>
 * </ul>
 *
 * <h2>Honesty note (round14-A residuals — do not read as verified)</h2>
 * <p>The bundled forge-shim does not yet declare or post some Forge-family events, so the
 * following Architectury events are <em>declared with the exact 13.0.8 shape</em> (mods can
 * reference/register them and they can be fired through {@code invoker()}), but have no automatic
 * Forge trigger in the current runtime: {@code ChatEvent.DECORATE/RECEIVED},
 * {@code BlockEvent.FALLING_LAND}, {@code EntityEvent.LIVING_CHECK_SPAWN/ADD/ENTER_SECTION/ANIMAL_TAME},
 * {@code InteractionEvent.FARMLAND_TRAMPLE}, {@code ExplosionEvent.PRE/DETONATE},
 * {@code ChunkEvent.SAVE_DATA/LOAD_DATA}, {@code LightningEvent.STRIKE},
 * {@code CommandPerformEvent.EVENT} and the {@code PlayerEvent} fields beyond
 * {@code PLAYER_JOIN}/{@code PLAYER_QUIT}. Likewise the reflective {@code LevelEvent} hook for
 * {@code SERVER_LEVEL_LOAD/UNLOAD/SAVE} is only exercised on its "event class absent → safe skip"
 * path in this repo's test suite; a real {@code LevelEvent} class needs to be added to forge-shim
 * (out of scope for this branch) before the load/unload/save delivery can be verified. Client
 * events are bridged by {@link ClientEventHandler} (client environment only); see that class for
 * its own residual list.</p>
 */
public final class EventHandler {

    private static boolean initialized;

    /** Mod event buses that already carry the {@code FMLCommonSetupEvent → SETUP} listener. */
    private static final Set<IEventBus> SETUP_BUSES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private EventHandler() {
    }

    /** Whether {@link #init()} has already subscribed the bridge (diagnostics/self-test). */
    public static boolean isInitialized() {
        return initialized;
    }

    /** Subscribe the Forge-family bus bridge once. Safe to call from every mod's initializer. */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            registerCommon();
        } catch (Throwable failure) {
            // Reset so a later attempt (e.g. after a class-loading fix) can retry the subscription.
            initialized = false;
            System.out.println("[Puzzle] architectury EventHandler.init bridge failed: " + failure);
            return;
        }
        try {
            registerModLifecycle();
        } catch (Throwable failure) {
            System.out.println("[Puzzle] architectury EventHandler mod-lifecycle bridge failed: " + failure);
        }
        if (Platform.getEnvironment() == Env.CLIENT) {
            try {
                ClientEventHandler.init();
            } catch (Throwable failure) {
                System.out.println("[Puzzle] architectury ClientEventHandler.init bridge failed: " + failure);
            }
        }
    }

    /**
     * Attach the {@code FMLCommonSetupEvent → LifecycleEvent.SETUP} listener to one mod event bus.
     * Idempotent per bus instance; returns {@code true} when the listener was newly attached.
     */
    public static synchronized boolean subscribeModBus(IEventBus modBus) {
        if (modBus == null || !SETUP_BUSES.add(modBus)) {
            return false;
        }
        modBus.addListener(EventPriority.NORMAL, false, FMLCommonSetupEvent.class,
                event -> LifecycleEvent.SETUP.invoker().run());
        return true;
    }

    /** Number of mod buses currently carrying the setup listener (diagnostics/self-test). */
    public static synchronized int subscribedModBusCount() {
        return SETUP_BUSES.size();
    }

    private static void registerModLifecycle() {
        try {
            ModLoadingContext context = ModLoadingContext.get();
            ModContainer active = context == null ? null : context.getActiveContainer();
            if (active != null) {
                subscribeModBus(active.getEventBus());
            }
        } catch (Throwable ignored) {
            // no active container bound (e.g. standalone self-test start-up)
        }
        try {
            for (IEventBus bus : ForgeLoaderSupport.allEventBuses()) {
                subscribeModBus(bus);
            }
        } catch (Throwable ignored) {
            // loader support unavailable
        }
    }

    private static void registerCommon() {
        IEventBus bus = MinecraftForge.EVENT_BUS;

        // ---------------------------------------------------------------- server lifecycle
        bus.addListener(EventPriority.NORMAL, false, ServerAboutToStartEvent.class,
                event -> LifecycleEvent.SERVER_BEFORE_START.invoker().stateChanged(event.getServer()));
        bus.addListener(EventPriority.NORMAL, false, ServerStartingEvent.class,
                event -> LifecycleEvent.SERVER_STARTING.invoker().stateChanged(event.getServer()));
        bus.addListener(EventPriority.NORMAL, false, ServerStartedEvent.class,
                event -> LifecycleEvent.SERVER_STARTED.invoker().stateChanged(event.getServer()));
        bus.addListener(EventPriority.NORMAL, false, ServerStoppingEvent.class,
                event -> LifecycleEvent.SERVER_STOPPING.invoker().stateChanged(event.getServer()));
        bus.addListener(EventPriority.NORMAL, false, ServerStoppedEvent.class,
                event -> LifecycleEvent.SERVER_STOPPED.invoker().stateChanged(event.getServer()));

        // Optional: LevelEvent.Load/Unload/Save when the runtime declares those Forge classes.
        subscribeLevelLifecycle("net.minecraftforge.event.level.LevelEvent$Load",
                LifecycleEvent.SERVER_LEVEL_LOAD);
        subscribeLevelLifecycle("net.minecraftforge.event.level.LevelEvent$Unload",
                LifecycleEvent.SERVER_LEVEL_UNLOAD);
        subscribeLevelLifecycle("net.minecraftforge.event.level.LevelEvent$Save",
                LifecycleEvent.SERVER_LEVEL_SAVE);

        // ---------------------------------------------------------------- ticks
        bus.addListener(EventPriority.NORMAL, false, ServerTickEvent.Pre.class,
                event -> TickEvent.SERVER_PRE.invoker().tick(event.getServer()));
        bus.addListener(EventPriority.NORMAL, false, ServerTickEvent.Post.class,
                event -> TickEvent.SERVER_POST.invoker().tick(event.getServer()));

        bus.addListener(EventPriority.NORMAL, false, LevelTickEvent.Pre.class, event -> {
            if (event.level instanceof ServerLevel serverLevel) {
                TickEvent.SERVER_LEVEL_PRE.invoker().tick(serverLevel);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, LevelTickEvent.Post.class, event -> {
            if (event.level instanceof ServerLevel serverLevel) {
                TickEvent.SERVER_LEVEL_POST.invoker().tick(serverLevel);
            }
        });

        bus.addListener(EventPriority.NORMAL, false, PlayerTickEvent.Pre.class,
                event -> TickEvent.PLAYER_PRE.invoker().tick(event.player));
        bus.addListener(EventPriority.NORMAL, false, PlayerTickEvent.Post.class,
                event -> TickEvent.PLAYER_POST.invoker().tick(event.player));

        // ---------------------------------------------------------------- player join/quit
        bus.addListener(EventPriority.NORMAL, false, PlayerLoggedInEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer serverPlayer) {
                PlayerEvent.PLAYER_JOIN.invoker().join(serverPlayer);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, PlayerLoggedOutEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer serverPlayer) {
                PlayerEvent.PLAYER_QUIT.invoker().quit(serverPlayer);
            }
        });

        // ---------------------------------------------------------------- commands
        bus.addListener(EventPriority.NORMAL, false, RegisterCommandsEvent.class, event ->
                CommandRegistrationEvent.EVENT.invoker().register(event.getDispatcher(),
                        event.getBuildContext(), event.getCommandSelection()));

        // ---------------------------------------------------------------- blocks
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.level.BlockEvent.BreakEvent.class, event -> {
                    if (event.getPlayer() instanceof ServerPlayer player
                            && event.getLevel() instanceof Level level) {
                        IntValue xp = new IntValue() {
                            @Override
                            public int getAsInt() {
                                return event.getExpToDrop();
                            }

                            @Override
                            public void accept(int value) {
                                event.setExpToDrop(value);
                            }

                            @Override
                            public void accept(Integer value) {
                                accept(value == null ? 0 : value.intValue());
                            }
                        };
                        EventResult result = BlockEvent.BREAK.invoker().breakBlock(level,
                                event.getPos(), event.getState(), player, xp);
                        if (result.isFalse()) {
                            event.setCanceled(true);
                        }
                    }
                });
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent.class, event -> {
                    if (event.getLevel() instanceof Level level) {
                        EventResult result = BlockEvent.PLACE.invoker().placeBlock(level,
                                event.getPos(), event.getState(), event.getEntity());
                        if (result.isFalse()) {
                            event.setCanceled(true);
                        }
                    }
                });

        // ---------------------------------------------------------------- entities
        bus.addListener(EventPriority.NORMAL, false, LivingDeathEvent.class, event -> {
            if (EntityEvent.LIVING_DEATH.invoker().die(event.getEntity(), event.getSource()).isFalse()) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, LivingHurtEvent.class, event -> {
            if (EntityEvent.LIVING_HURT.invoker().hurt(event.getEntity(), event.getSource(),
                    event.getAmount()).isFalse()) {
                event.setCanceled(true);
            }
        });

        // ---------------------------------------------------------------- loot tables
        bus.addListener(EventPriority.NORMAL, false, LootTableLoadEvent.class, event -> {
            ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, event.getName());
            LootEvent.MODIFY_LOOT_TABLE.invoker().modifyLootTable(key,
                    new LootTableModificationContextImpl(event.getTable()), true);
        });

        // ---------------------------------------------------------------- interaction
        bus.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.RightClickItem.class, event -> {
            CompoundEventResult<ItemStack> result = InteractionEvent.RIGHT_CLICK_ITEM.invoker()
                    .click(event.getEntity(), event.getHand());
            if (result.isPresent()) {
                event.setCanceled(true);
                event.setCancellationResult(result.result().asMinecraft());
            }
        });
        bus.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.RightClickBlock.class, event -> {
            EventResult result = InteractionEvent.RIGHT_CLICK_BLOCK.invoker()
                    .click(event.getEntity(), event.getHand(), event.getPos(), event.getFace());
            if (result.isPresent()) {
                event.setCanceled(true);
                event.setCancellationResult(result.asMinecraft());
                event.setUseBlock(PlayerInteractEvent.Result.DENY);
                event.setUseItem(PlayerInteractEvent.Result.DENY);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.LeftClickBlock.class, event -> {
            if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) {
                return;
            }
            EventResult result = InteractionEvent.LEFT_CLICK_BLOCK.invoker()
                    .click(event.getEntity(), event.getHand(), event.getPos(), event.getFace());
            if (result.isPresent()) {
                event.setCanceled(true);
                PlayerInteractEvent.Result allow = result.isTrue()
                        ? PlayerInteractEvent.Result.ALLOW : PlayerInteractEvent.Result.DENY;
                event.setUseBlock(allow);
                event.setUseItem(allow);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.EntityInteract.class, event -> {
            EventResult result = InteractionEvent.INTERACT_ENTITY.invoker()
                    .interact(event.getEntity(), event.getTarget(), event.getHand());
            if (result.isPresent()) {
                event.setCanceled(true);
                event.setCancellationResult(result.asMinecraft());
            }
        });

        // ---------------------------------------------------------------- chat
        bus.addListener(EventPriority.NORMAL, false, ServerChatEvent.class, event -> {
            ChatEvent.ChatComponent component = new ChatEvent.ChatComponent() {
                @Override
                public Component get() {
                    return event.getComponent();
                }

                @Override
                public void set(Component replacement) {
                    event.setComponent(replacement);
                }
            };
            ChatEvent.DECORATE.invoker().decorate((ServerPlayer) event.getPlayer(), component);
            EventResult received = ChatEvent.RECEIVED.invoker()
                    .received((ServerPlayer) event.getPlayer(), event.getComponent());
            if (received != null && received.isFalse()) {
                event.setCanceled(true);
            }
        });

        // ---------------------------------------------------------------- command
        bus.addListener(EventPriority.NORMAL, false, CommandEvent.class, event -> {
            CommandPerformEvent performEvent =
                    new CommandPerformEvent(event.getParseResults(), event.getException());
            CommandPerformEvent.EVENT.invoker().act(performEvent);
            event.setParseResults(performEvent.getResults());
            event.setException(performEvent.getThrowable());
        });

        // ---------------------------------------------------------------- block
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.level.BlockEvent.FallingBlockLandEvent.class, event -> {
            if (event.getLevel() instanceof Level level) {
                BlockEvent.FALLING_LAND.invoker().onLand(level, event.getPos(), event.getState(),
                        event.getLandingState(), event.getEntity());
            }
        });

        // ---------------------------------------------------------------- entity
        bus.addListener(EventPriority.NORMAL, false, FinalizeSpawnEvent.class, event -> {
            EventResult result = EntityEvent.LIVING_CHECK_SPAWN.invoker()
                    .canSpawn(event.getEntity(), event.getLevel(), event.getX(), event.getY(),
                            event.getZ(), event.getSpawnType(), event.getSpawner());
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, event -> {
            EventResult result = EntityEvent.ADD.invoker().add(event.getEntity(), event.getLevel());
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, EntityEnterSectionEvent.class, event ->
                EntityEvent.ENTER_SECTION.invoker().enterSection(event.getEntity(),
                        event.getNewSectionX(), event.getNewSectionY(), event.getNewSectionZ(),
                        event.getOldSectionX(), event.getOldSectionY(), event.getOldSectionZ()));
        bus.addListener(EventPriority.NORMAL, false, AnimalTameEvent.class, event -> {
            EventResult result = EntityEvent.ANIMAL_TAME.invoker().tame(event.getEntity(), event.getTamer());
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });

        // ---------------------------------------------------------------- farmland
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.level.BlockEvent.FarmlandTrampleEvent.class, event -> {
            if (event.getLevel() instanceof Level level) {
                EventResult result = InteractionEvent.FARMLAND_TRAMPLE.invoker()
                        .trample(level, event.getPos(), event.getState(),
                                event.getFallDistance(), event.getEntity());
                if (result.isFalse()) {
                    event.setCanceled(true);
                }
            }
        });

        // ---------------------------------------------------------------- explosion
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.level.ExplosionEvent.Start.class, event -> {
            EventResult result = ExplosionEvent.PRE.invoker().explode(event.getLevel(), event.getExplosion());
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.level.ExplosionEvent.Detonate.class, event ->
                ExplosionEvent.DETONATE.invoker().explode(event.getLevel(), event.getExplosion(),
                        event.getAffectedEntities()));

        // ---------------------------------------------------------------- chunk data
        bus.addListener(EventPriority.NORMAL, false, ChunkDataEvent.Save.class, event -> {
            if (event.getLevel() instanceof ServerLevel serverLevel) {
                ChunkEvent.SAVE_DATA.invoker().save(event.getChunk(), serverLevel, event.getData());
            }
        });
        bus.addListener(EventPriority.NORMAL, false, ChunkDataEvent.Load.class, event -> {
            if (event.getLevel() instanceof ServerLevel serverLevel) {
                ChunkEvent.LOAD_DATA.invoker().load(event.getChunk(), serverLevel, event.getData());
            }
        });

        // ---------------------------------------------------------------- lightning
        bus.addListener(EventPriority.NORMAL, false, EntityStruckByLightningEvent.class, event ->
                LightningEvent.STRIKE.invoker().onStrike(event.getLightning(), event.getLevel(),
                        event.getPos(), event.getAffectedEntities()));

        // ---------------------------------------------------------------- player
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent.class, event ->
                PlayerEvent.PLAYER_RESPAWN.invoker()
                        .respawn((ServerPlayer) event.getEntity(), event.isConqueredEnd(),
                                event.getRemovalReason()));
        bus.addListener(EventPriority.NORMAL, false, AdvancementEvent.AdvancementEarnEvent.class, event ->
                PlayerEvent.PLAYER_ADVANCEMENT.invoker()
                        .award((ServerPlayer) event.getPlayer(), event.getAdvancement()));
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.entity.player.PlayerEvent.Clone.class, event ->
                PlayerEvent.PLAYER_CLONE.invoker()
                        .clone((ServerPlayer) event.getOldPlayer(), (ServerPlayer) event.getEntity(),
                                event.getWasDeath()));
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.entity.player.PlayerEvent.ItemCraftedEvent.class, event ->
                PlayerEvent.CRAFT_ITEM.invoker()
                        .craft(event.getEntity(), event.getCrafting(), event.getCraftMatrix()));
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.entity.player.PlayerEvent.ItemSmeltedEvent.class, event ->
                PlayerEvent.SMELT_ITEM.invoker().smelt(event.getEntity(), event.getSmelting()));
        bus.addListener(EventPriority.NORMAL, false, ItemEntityPickupEvent.Pre.class, event -> {
            EventResult result = PlayerEvent.PICKUP_ITEM_PRE.invoker()
                    .canPickup(event.getPlayer(), event.getItemEntity(), event.getStack());
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, ItemEntityPickupEvent.Post.class, event ->
                PlayerEvent.PICKUP_ITEM_POST.invoker()
                        .pickup(event.getPlayer(), event.getItemEntity(), event.getStack()));
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent.class, event ->
                PlayerEvent.CHANGE_DIMENSION.invoker()
                        .change((ServerPlayer) event.getEntity(), event.getFrom(), event.getTo()));
        bus.addListener(EventPriority.NORMAL, false, ItemTossEvent.class, event -> {
            EventResult result = PlayerEvent.DROP_ITEM.invoker().drop(event.getPlayer(), event.getEntity());
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, PlayerContainerEvent.Open.class, event ->
                PlayerEvent.OPEN_MENU.invoker().open(event.getPlayer(), event.getContainerMenu()));
        bus.addListener(EventPriority.NORMAL, false, PlayerContainerEvent.Close.class, event ->
                PlayerEvent.CLOSE_MENU.invoker().close(event.getPlayer(), event.getContainerMenu()));
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.entity.player.PlayerEvent.FillBucketEvent.class, event ->
                PlayerEvent.FILL_BUCKET.invoker()
                        .fill(event.getEntity(), event.getLevel(), event.getStack(), event.getTarget()));
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.entity.player.PlayerEvent.AttackEntityEvent.class, event -> {
            EventResult result = PlayerEvent.ATTACK_ENTITY.invoker()
                    .attack(event.getEntity(), event.getEntity().level(), event.getTarget(),
                            event.getHand(), event.getHitResult());
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });
    }

    /**
     * Subscribe to a Forge {@code LevelEvent} subclass by name when it exists on the runtime
     * classpath; silently skipped otherwise. Uses {@code getLevel()} (the Forge LevelEvent API) and
     * forwards {@link ServerLevel} instances only.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void subscribeLevelLifecycle(String className,
                                                Event<LifecycleEvent.ServerLevelState> event) {
        Class<?> eventClass;
        try {
            eventClass = Class.forName(className, false, EventHandler.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError missing) {
            return;
        }
        if (!net.minecraftforge.eventbus.api.Event.class.isAssignableFrom(eventClass)) {
            return;
        }
        java.util.function.Consumer rawHandler = forgeEvent -> {
            Object level = invokeNoArg(forgeEvent, "getLevel");
            if (level instanceof ServerLevel serverLevel) {
                event.invoker().act(serverLevel);
            }
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, (Class) eventClass, rawHandler);
    }

    private static Object invokeNoArg(Object target, String method) {
        try {
            return target.getClass().getMethod(method).invoke(target);
        } catch (ReflectiveOperationException absent) {
            return null;
        }
    }

    /** Whether the optional Forge {@code LevelEvent} classes were found (diagnostics). */
    public static boolean levelEventsPresent() {
        try {
            Class.forName("net.minecraftforge.event.level.LevelEvent$Load", false,
                    EventHandler.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError missing) {
            return false;
        }
    }
}