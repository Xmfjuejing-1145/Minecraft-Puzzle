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
package net.minecraftforge.impl;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

/**
 * Fallback {@link net.minecraftforge.common.capabilities.ICapabilityProvider} attached to a player
 * at entity creation. Supplies the player's main inventory as an {@link IItemHandler} under
 * {@link ForgeCapabilities#ITEM_HANDLER}; any provider a mod attaches through
 * {@code AttachCapabilitiesEvent} is attached first and therefore wins resolution.
 */
final class PlayerItemHandlerProvider implements ICapabilityProvider {

    private final Player player;

    PlayerItemHandlerProvider(Player player) {
        this.player = player;
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            LazyOptional<IItemHandler> handler = LazyOptional.of(() -> new PlayerMainInvWrapper(player));
            return handler.cast();
        }
        return LazyOptional.empty();
    }
}
