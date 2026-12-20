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
package dev.architectury.hooks.client.screen;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/**
 * Architectury screen access view handed to {@code ClientGuiEvent.INIT_PRE/INIT_POST}
 * listeners (13.0.8 shape).
 */
public interface ScreenAccess {

    Screen getScreen();

    List<NarratableEntry> getNarratables();

    List<Renderable> getRenderables();

    <T extends AbstractWidget & Renderable & NarratableEntry> T addRenderableWidget(T widget);

    <T extends Renderable> T addRenderableOnly(T renderable);

    <T extends GuiEventListener & NarratableEntry> T addWidget(T widget);
}