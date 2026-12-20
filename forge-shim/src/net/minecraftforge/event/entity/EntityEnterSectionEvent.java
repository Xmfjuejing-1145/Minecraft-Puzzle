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
package net.minecraftforge.event.entity;

import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.EntityEvent;

/**
 * Forge entity-section transition event (1.21.1 shape).
 *
 * <p>Fired when an entity crosses a chunk-section boundary, carrying the new and old section
 * coordinates. The Architectury bridge maps this to {@code EntityEvent.ENTER_SECTION}.</p>
 */
public class EntityEnterSectionEvent extends EntityEvent {

    private final int newSectionX;
    private final int newSectionY;
    private final int newSectionZ;
    private final int oldSectionX;
    private final int oldSectionY;
    private final int oldSectionZ;

    public EntityEnterSectionEvent(Entity entity, int newSectionX, int newSectionY, int newSectionZ,
                                   int oldSectionX, int oldSectionY, int oldSectionZ) {
        super(entity);
        this.newSectionX = newSectionX;
        this.newSectionY = newSectionY;
        this.newSectionZ = newSectionZ;
        this.oldSectionX = oldSectionX;
        this.oldSectionY = oldSectionY;
        this.oldSectionZ = oldSectionZ;
    }

    public int getNewSectionX() {
        return newSectionX;
    }

    public int getNewSectionY() {
        return newSectionY;
    }

    public int getNewSectionZ() {
        return newSectionZ;
    }

    public int getOldSectionX() {
        return oldSectionX;
    }

    public int getOldSectionY() {
        return oldSectionY;
    }

    public int getOldSectionZ() {
        return oldSectionZ;
    }
}
