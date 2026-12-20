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
package net.minecraftforge.event.entity.living;

import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.eventbus.api.Cancelable;

/**
 * Forge animal-tame event (1.21.1 shape).
 *
 * <p>Fired when a player tames an animal; cancelling breaks the taming. The Architectury bridge
 * maps this to {@code EntityEvent.ANIMAL_TAME} ({@code tame(animal, player)}).</p>
 */
@Cancelable
public class AnimalTameEvent extends LivingEvent {

    private final Player tamer;

    public AnimalTameEvent(Animal animal, Player tamer) {
        super(animal);
        this.tamer = tamer;
    }

    @Override
    public Animal getEntity() {
        return (Animal) super.getEntity();
    }

    public Player getTamer() {
        return tamer;
    }
}
