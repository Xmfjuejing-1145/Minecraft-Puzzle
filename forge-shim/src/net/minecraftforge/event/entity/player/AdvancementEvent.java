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

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.Event;

/**
 * Forge advancement events (1.21.1 shape).
 *
 * <p>{@link AdvancementEarnEvent} mirrors the NeoForge {@code AdvancementEvent.AdvancementEarnEvent}
 * fired when a player earns an advancement. The Architectury bridge maps it to
 * {@code PlayerEvent.PLAYER_ADVANCEMENT}.</p>
 */
public abstract class AdvancementEvent extends Event {

    private final Player player;
    private final AdvancementHolder advancement;

    protected AdvancementEvent(Player player, AdvancementHolder advancement) {
        this.player = player;
        this.advancement = advancement;
    }

    public Player getPlayer() {
        return player;
    }

    public AdvancementHolder getAdvancement() {
        return advancement;
    }

    /** Fired when a player earns an advancement. */
    public static class AdvancementEarnEvent extends AdvancementEvent {

        public AdvancementEarnEvent(Player player, AdvancementHolder advancement) {
            super(player, advancement);
        }
    }
}
