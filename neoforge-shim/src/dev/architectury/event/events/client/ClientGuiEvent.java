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
package dev.architectury.event.events.client;

import dev.architectury.event.CompoundEventResult;
import dev.architectury.event.Event;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventResult;
import dev.architectury.hooks.client.screen.ScreenAccess;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.List;

/**
 * Architectury API 13.0.8 {@code dev.architectury.event.events.client.ClientGuiEvent} (fields and
 * nested listener interfaces verified against {@code architectury-13.0.8-neoforge.jar} with
 * {@code javap}).
 *
 * <p>Bridged by {@code dev.architectury.event.ClientEventHandler.init()}:</p>
 * <ul>
 *   <li>{@link #RENDER_HUD} ← Forge {@code RenderGuiOverlayEvent.Post} (delta tracker adapted from
 *       the event's partial tick).</li>
 *   <li>{@link #INIT_PRE} ← {@code ScreenEvent.Init.Pre} (a false result cancels the screen init);
 *       {@link #INIT_POST} ← {@code ScreenEvent.Init.Post}.</li>
 *   <li>{@link #RENDER_PRE} ← {@code ScreenEvent.Render.Pre} (a false result cancels the render);
 *       {@link #RENDER_POST} ← {@code ScreenEvent.Render.Post}.</li>
 *   <li>{@link #SET_SCREEN} ← {@code ScreenEvent.Opening} (a present result cancels the opening or
 *       replaces the new screen).</li>
 * </ul>
 *
 * <p><b>诚实限制</b>：{@link #DEBUG_TEXT_LEFT}/{@link #DEBUG_TEXT_RIGHT} 依赖 Forge
 * {@code CustomizeGuiOverlayEvent.DebugText}，当前 forge-shim 只有
 * {@code CustomizeGuiOverlayEvent.Chat}，没有 DebugText 事件类；
 * {@link #RENDER_CONTAINER_BACKGROUND}/{@link #RENDER_CONTAINER_FOREGROUND} 依赖 Forge
 * {@code ContainerScreenEvent.Render.Background/Foreground}，当前 forge-shim 没有该事件类。这四个
 * 事件已按 13.0.8 形状声明并可通过 {@code invoker()} 主动发布，但暂无自动触发桥（记录残余）。</p>
 */
public interface ClientGuiEvent {

    Event<RenderHud> RENDER_HUD = EventFactory.createLoop(RenderHud.class);

    Event<DebugText> DEBUG_TEXT_LEFT = EventFactory.createLoop(DebugText.class);

    Event<DebugText> DEBUG_TEXT_RIGHT = EventFactory.createLoop(DebugText.class);

    Event<ScreenInitPre> INIT_PRE = EventFactory.createEventResult(ScreenInitPre.class);

    Event<ScreenInitPost> INIT_POST = EventFactory.createLoop(ScreenInitPost.class);

    Event<ScreenRenderPre> RENDER_PRE = EventFactory.createEventResult(ScreenRenderPre.class);

    Event<ScreenRenderPost> RENDER_POST = EventFactory.createLoop(ScreenRenderPost.class);

    Event<ContainerScreenRenderBackground> RENDER_CONTAINER_BACKGROUND =
            EventFactory.createLoop(ContainerScreenRenderBackground.class);

    Event<ContainerScreenRenderForeground> RENDER_CONTAINER_FOREGROUND =
            EventFactory.createLoop(ContainerScreenRenderForeground.class);

    Event<SetScreen> SET_SCREEN = EventFactory.createCompoundEventResult(SetScreen.class);

    interface RenderHud {
        void renderHud(GuiGraphics graphics, DeltaTracker delta);
    }

    interface DebugText {
        void gatherText(List<String> text);
    }

    interface ScreenInitPre {
        EventResult init(Screen screen, ScreenAccess access);
    }

    interface ScreenInitPost {
        void init(Screen screen, ScreenAccess access);
    }

    interface ScreenRenderPre {
        EventResult render(Screen screen, GuiGraphics graphics, int mouseX, int mouseY,
                           DeltaTracker delta);
    }

    interface ScreenRenderPost {
        void render(Screen screen, GuiGraphics graphics, int mouseX, int mouseY, DeltaTracker delta);
    }

    interface ContainerScreenRenderBackground {
        void render(AbstractContainerScreen<?> screen, GuiGraphics graphics, int mouseX, int mouseY,
                    float delta);
    }

    interface ContainerScreenRenderForeground {
        void render(AbstractContainerScreen<?> screen, GuiGraphics graphics, int mouseX, int mouseY,
                    float delta);
    }

    interface SetScreen {
        CompoundEventResult<Screen> modifyScreen(Screen screen);
    }
}