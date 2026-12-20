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

import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientLifecycleEvent;
import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.impl.ScreenAccessImpl;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ClientStartedEvent;
import net.minecraftforge.client.event.ClientStoppingEvent;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent.LevelTickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.impl.ForgeLoaderSupport;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Client-side half of the Architectury 13.0.8 event bridge ({@code EventHandlerImplClient} in
 * upstream). Only loaded when {@link dev.architectury.platform.Platform#getEnvironment()} is
 * {@code CLIENT}: {@link EventHandler#init()} guards the call, so a dedicated server never links
 * the client classes referenced here.
 *
 * <p>Bridge mappings (mirroring upstream {@code EventHandlerImplClient}; shape verified against
 * {@code architectury-13.0.8-neoforge.jar} with {@code javap}):</p>
 * <ul>
 *   <li>{@code TickEvent.ClientTickEvent.Pre/Post} → {@code ClientTickEvent.CLIENT_PRE/POST} with
 *       {@code Minecraft.getInstance()};</li>
 *   <li>{@code TickEvent.LevelTickEvent.Pre/Post} for a {@link ClientLevel} →
 *       {@code ClientTickEvent.CLIENT_LEVEL_PRE/POST};</li>
 *   <li>{@code ClientPlayerNetworkEvent.LoggingIn/LoggingOut/Clone} →
 *       {@code ClientPlayerEvent.CLIENT_PLAYER_JOIN/QUIT/RESPAWN} (old player, new player);</li>
 *   <li>{@code PlayerInteractEvent.LeftClickEmpty/RightClickEmpty} →
 *       {@code InteractionEvent.CLIENT_LEFT_CLICK_AIR/CLIENT_RIGHT_CLICK_AIR};</li>
 *   <li>{@code ScreenEvent.Init.Pre/Post} → {@code ClientGuiEvent.INIT_PRE/INIT_POST} (with a
 *       {@link ScreenAccessImpl}; a false pre-result cancels the event);</li>
 *   <li>{@code ScreenEvent.Render.Pre/Post} → {@code ClientGuiEvent.RENDER_PRE/RENDER_POST}
 *       (partial tick adapted through a {@link DeltaTracker}; a false pre-result cancels);</li>
 *   <li>{@code ScreenEvent.Opening} → {@code ClientGuiEvent.SET_SCREEN} (present result: false
 *       cancels, non-null object replaces the new screen);</li>
 *   <li>{@code RenderGuiOverlayEvent.Post} → {@code ClientGuiEvent.RENDER_HUD} (delta tracker
 *       adapted from the event's partial tick);</li>
 *   <li>mod-bus {@code FMLClientSetupEvent} → {@code ClientLifecycleEvent.CLIENT_SETUP} with
 *       {@code Minecraft.getInstance()}.</li>
 * </ul>
 *
 * <p><b>诚实限制</b>：{@code ClientLifecycleEvent.CLIENT_STARTED}/{@code CLIENT_STOPPING}（上游来自
 * {@code MixinMinecraft}）、{@code CLIENT_LEVEL_LOAD}（上游来自客户端 level 加载 mixin）、
 * {@code ClientGuiEvent.DEBUG_TEXT_LEFT/RIGHT}（需要 Forge {@code CustomizeGuiOverlayEvent.DebugText}，
 * forge-shim 没有该类）、{@code ClientGuiEvent.RENDER_CONTAINER_BACKGROUND/FOREGROUND}（需要 Forge
 * {@code ContainerScreenEvent.Render.Background/Foreground}，forge-shim 没有该类）已按 13.0.8 形状声明，
 * 但自动触发桥的 Forge 事件/ mixin 在当前运行时不具备（记录残余）。</p>
 */
public final class ClientEventHandler {

    private static boolean initialized;

    private static final Set<IEventBus> CLIENT_SETUP_BUSES =
            Collections.newSetFromMap(new IdentityHashMap<>());

    private ClientEventHandler() {
    }

    /** Whether the client bridge has been subscribed. */
    public static boolean isInitialized() {
        return initialized;
    }

    /** Subscribe the client-side bridge once. Called by {@link EventHandler#init()} on clients. */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        try {
            registerClientBus();
        } catch (Throwable failure) {
            initialized = false;
            System.out.println("[Puzzle] architectury ClientEventHandler.init bridge failed: " + failure);
            return;
        }
        try {
            registerClientSetup();
        } catch (Throwable failure) {
            System.out.println("[Puzzle] architectury ClientEventHandler setup bridge failed: " + failure);
        }
    }

    /** Attach {@code FMLClientSetupEvent → CLIENT_SETUP} to one mod bus (idempotent per bus). */
    public static synchronized boolean subscribeModBus(IEventBus modBus) {
        if (modBus == null || !CLIENT_SETUP_BUSES.add(modBus)) {
            return false;
        }
        modBus.addListener(EventPriority.NORMAL, false, FMLClientSetupEvent.class,
                event -> ClientLifecycleEvent.CLIENT_SETUP.invoker().stateChanged(Minecraft.getInstance()));
        return true;
    }

    private static void registerClientSetup() {
        try {
            ModLoadingContext context = ModLoadingContext.get();
            ModContainer active = context == null ? null : context.getActiveContainer();
            if (active != null) {
                subscribeModBus(active.getEventBus());
            }
        } catch (Throwable ignored) {
            // no active container bound
        }
        try {
            for (IEventBus bus : ForgeLoaderSupport.allEventBuses()) {
                subscribeModBus(bus);
            }
        } catch (Throwable ignored) {
            // loader support unavailable
        }
    }

    private static void registerClientBus() {
        IEventBus bus = MinecraftForge.EVENT_BUS;

        // ------------------------------------------------------------ ticks
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.TickEvent.ClientTickEvent.Pre.class,
                event -> ClientTickEvent.CLIENT_PRE.invoker().tick(Minecraft.getInstance()));
        bus.addListener(EventPriority.NORMAL, false,
                net.minecraftforge.event.TickEvent.ClientTickEvent.Post.class,
                event -> ClientTickEvent.CLIENT_POST.invoker().tick(Minecraft.getInstance()));
        bus.addListener(EventPriority.NORMAL, false, LevelTickEvent.Pre.class, event -> {
            if (event.level instanceof ClientLevel clientLevel) {
                ClientTickEvent.CLIENT_LEVEL_PRE.invoker().tick(clientLevel);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, LevelTickEvent.Post.class, event -> {
            if (event.level instanceof ClientLevel clientLevel) {
                ClientTickEvent.CLIENT_LEVEL_POST.invoker().tick(clientLevel);
            }
        });

        // ------------------------------------------------------------ client player network
        bus.addListener(EventPriority.NORMAL, false, ClientPlayerNetworkEvent.LoggingIn.class,
                event -> ClientPlayerEvent.CLIENT_PLAYER_JOIN.invoker().join(event.getPlayer()));
        bus.addListener(EventPriority.NORMAL, false, ClientPlayerNetworkEvent.LoggingOut.class,
                event -> ClientPlayerEvent.CLIENT_PLAYER_QUIT.invoker().quit(event.getPlayer()));
        bus.addListener(EventPriority.NORMAL, false, ClientPlayerNetworkEvent.Clone.class,
                event -> ClientPlayerEvent.CLIENT_PLAYER_RESPAWN.invoker()
                        .respawn(event.getOldPlayer(), event.getNewPlayer()));

        // ------------------------------------------------------------ click air
        bus.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.LeftClickEmpty.class,
                event -> InteractionEvent.CLIENT_LEFT_CLICK_AIR.invoker()
                        .click(event.getEntity(), event.getHand()));
        bus.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.RightClickEmpty.class,
                event -> InteractionEvent.CLIENT_RIGHT_CLICK_AIR.invoker()
                        .click(event.getEntity(), event.getHand()));

        // ------------------------------------------------------------ screens
        bus.addListener(EventPriority.NORMAL, false, ScreenEvent.Init.Pre.class, event -> {
            Screen screen = event.getScreen();
            EventResult result = ClientGuiEvent.INIT_PRE.invoker().init(screen, new ScreenAccessImpl(screen));
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, ScreenEvent.Init.Post.class, event -> {
            Screen screen = event.getScreen();
            ClientGuiEvent.INIT_POST.invoker().init(screen, new ScreenAccessImpl(screen));
        });
        bus.addListener(EventPriority.NORMAL, false, ScreenEvent.Render.Pre.class, event -> {
            EventResult result = ClientGuiEvent.RENDER_PRE.invoker().render(event.getScreen(),
                    event.getGuiGraphics(), event.getMouseX(), event.getMouseY(),
                    deltaTracker(event.getPartialTick()));
            if (result.isFalse()) {
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.NORMAL, false, ScreenEvent.Render.Post.class, event ->
                ClientGuiEvent.RENDER_POST.invoker().render(event.getScreen(), event.getGuiGraphics(),
                        event.getMouseX(), event.getMouseY(), deltaTracker(event.getPartialTick())));
        bus.addListener(EventPriority.NORMAL, false, ScreenEvent.Opening.class, event -> {
            CompoundEventResult<Screen> result =
                    ClientGuiEvent.SET_SCREEN.invoker().modifyScreen(event.getNewScreen());
            if (result.isPresent()) {
                if (result.isFalse()) {
                    event.setCanceled(true);
                } else if (result.object() != null) {
                    event.setNewScreen(result.object());
                }
            }
        });

        // ------------------------------------------------------------ HUD
        bus.addListener(EventPriority.NORMAL, false, RenderGuiOverlayEvent.Post.class, event ->
                ClientGuiEvent.RENDER_HUD.invoker().renderHud(event.getGuiGraphics(),
                        deltaTracker(event.getPartialTick())));

        // ------------------------------------------------------------ client lifecycle
        bus.addListener(EventPriority.NORMAL, false, ClientStartedEvent.class,
                event -> ClientLifecycleEvent.CLIENT_STARTED.invoker()
                        .stateChanged(Minecraft.getInstance()));
        bus.addListener(EventPriority.NORMAL, false, ClientStoppingEvent.class,
                event -> ClientLifecycleEvent.CLIENT_STOPPING.invoker()
                        .stateChanged(Minecraft.getInstance()));
        bus.addListener(EventPriority.NORMAL, false, LevelEvent.Load.class, event -> {
            if (event.getLevel() instanceof ClientLevel clientLevel) {
                ClientLifecycleEvent.CLIENT_LEVEL_LOAD.invoker().act(clientLevel);
            }
        });

        // ------------------------------------------------------------ debug text
        bus.addListener(EventPriority.NORMAL, false, CustomizeGuiOverlayEvent.DebugText.class, event -> {
            ClientGuiEvent.DEBUG_TEXT_LEFT.invoker().gatherText(event.getLeftTexts());
            ClientGuiEvent.DEBUG_TEXT_RIGHT.invoker().gatherText(event.getRightTexts());
        });

        // ------------------------------------------------------------ container screens
        bus.addListener(EventPriority.NORMAL, false, ContainerScreenEvent.Render.Background.class,
                event -> ClientGuiEvent.RENDER_CONTAINER_BACKGROUND.invoker()
                        .render(event.getScreen(), event.getGuiGraphics(), event.getMouseX(),
                                event.getMouseY(), event.getPartialTick()));
        bus.addListener(EventPriority.NORMAL, false, ContainerScreenEvent.Render.Foreground.class,
                event -> ClientGuiEvent.RENDER_CONTAINER_FOREGROUND.invoker()
                        .render(event.getScreen(), event.getGuiGraphics(), event.getMouseX(),
                                event.getMouseY(), event.getPartialTick()));
    }

    /** Adapts a vanilla partial-tick float to a {@link DeltaTracker} (no render thread needed). */
    private static DeltaTracker deltaTracker(float partialTick) {
        return new DeltaTracker() {
            @Override
            public float getGameTimeDeltaTicks() {
                return partialTick;
            }

            @Override
            public float getGameTimeDeltaPartialTick(boolean paused) {
                return partialTick;
            }

            @Override
            public float getRealtimeDeltaTicks() {
                return partialTick;
            }
        };
    }

    /**
     * Convenience for tests and probes: feeds a {@code LocalPlayer} through the client respawn
     * mapping shape (old, new) without constructing a Forge event.
     */
    public static void fireClientRespawn(LocalPlayer oldPlayer, LocalPlayer newPlayer) {
        ClientPlayerEvent.CLIENT_PLAYER_RESPAWN.invoker().respawn(oldPlayer, newPlayer);
    }
}