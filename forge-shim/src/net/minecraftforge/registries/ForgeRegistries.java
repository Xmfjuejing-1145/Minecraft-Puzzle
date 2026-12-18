/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package net.minecraftforge.registries;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Forge's registry handles. Each field wraps the matching vanilla registry, so a lookup through
 * {@code ForgeRegistries.ITEMS} sees exactly the entries Puzzle registered.
 */
public final class ForgeRegistries {

    public static final IForgeRegistry<net.minecraft.world.level.block.Block> BLOCKS =
            new VanillaBacked<>(BuiltInRegistries.BLOCK);
    public static final IForgeRegistry<net.minecraft.world.level.material.Fluid> FLUIDS =
            new VanillaBacked<>(BuiltInRegistries.FLUID);
    public static final IForgeRegistry<net.minecraft.world.item.Item> ITEMS =
            new VanillaBacked<>(BuiltInRegistries.ITEM);
    public static final IForgeRegistry<net.minecraft.world.effect.MobEffect> MOB_EFFECTS =
            new VanillaBacked<>(BuiltInRegistries.MOB_EFFECT);
    public static final IForgeRegistry<net.minecraft.sounds.SoundEvent> SOUND_EVENTS =
            new VanillaBacked<>(BuiltInRegistries.SOUND_EVENT);
    public static final IForgeRegistry<net.minecraft.world.item.alchemy.Potion> POTIONS =
            new VanillaBacked<>(BuiltInRegistries.POTION);
    public static final IForgeRegistry<net.minecraft.world.entity.EntityType<?>> ENTITY_TYPES =
            new VanillaBacked<>(BuiltInRegistries.ENTITY_TYPE);
    public static final IForgeRegistry<net.minecraft.world.level.block.entity.BlockEntityType<?>>
            BLOCK_ENTITY_TYPES = new VanillaBacked<>(BuiltInRegistries.BLOCK_ENTITY_TYPE);
    public static final IForgeRegistry<net.minecraft.core.particles.ParticleType<?>> PARTICLE_TYPES =
            new VanillaBacked<>(BuiltInRegistries.PARTICLE_TYPE);
    public static final IForgeRegistry<net.minecraft.world.inventory.MenuType<?>> MENU_TYPES =
            new VanillaBacked<>(BuiltInRegistries.MENU);
    public static final IForgeRegistry<net.minecraft.world.item.crafting.RecipeType<?>> RECIPE_TYPES =
            new VanillaBacked<>(BuiltInRegistries.RECIPE_TYPE);
    public static final IForgeRegistry<net.minecraft.world.item.crafting.RecipeSerializer<?>>
            RECIPE_SERIALIZERS = new VanillaBacked<>(BuiltInRegistries.RECIPE_SERIALIZER);
    public static final IForgeRegistry<net.minecraft.world.entity.ai.attributes.Attribute> ATTRIBUTES =
            new VanillaBacked<>(BuiltInRegistries.ATTRIBUTE);
    public static final IForgeRegistry<net.minecraft.commands.synchronization.ArgumentTypeInfo<?, ?>>
            COMMAND_ARGUMENT_TYPES = new VanillaBacked<>(BuiltInRegistries.COMMAND_ARGUMENT_TYPE);
    public static final IForgeRegistry<net.minecraft.world.entity.ai.village.poi.PoiType> POI_TYPES =
            new VanillaBacked<>(BuiltInRegistries.POINT_OF_INTEREST_TYPE);
    public static final IForgeRegistry<net.minecraft.world.entity.npc.VillagerProfession>
            VILLAGER_PROFESSIONS = new VanillaBacked<>(BuiltInRegistries.VILLAGER_PROFESSION);
    public static final IForgeRegistry<net.minecraft.world.item.CreativeModeTab> CREATIVE_MODE_TABS =
            new VanillaBacked<>(BuiltInRegistries.CREATIVE_MODE_TAB);
    public static final IForgeRegistry<net.minecraft.core.component.DataComponentType<?>>
            DATA_COMPONENT_TYPES = new VanillaBacked<>(BuiltInRegistries.DATA_COMPONENT_TYPE);
    public static final IForgeRegistry<net.minecraft.stats.StatType<?>> STAT_TYPES =
            new VanillaBacked<>(BuiltInRegistries.STAT_TYPE);
    public static final IForgeRegistry<net.minecraft.world.entity.schedule.Activity> ACTIVITIES =
            new VanillaBacked<>(BuiltInRegistries.ACTIVITY);
    public static final IForgeRegistry<net.minecraft.world.entity.schedule.Schedule> SCHEDULES =
            new VanillaBacked<>(BuiltInRegistries.SCHEDULE);
    public static final IForgeRegistry<net.minecraft.world.entity.ai.memory.MemoryModuleType<?>>
            MEMORY_MODULE_TYPES = new VanillaBacked<>(BuiltInRegistries.MEMORY_MODULE_TYPE);
    public static final IForgeRegistry<net.minecraft.world.entity.ai.sensing.SensorType<?>> SENSOR_TYPES =
            new VanillaBacked<>(BuiltInRegistries.SENSOR_TYPE);

    private ForgeRegistries() {
    }

    /** Registry keys as Forge exposes them ({@code ForgeRegistries.Keys.ITEMS}, ...). */
    public static final class Keys {
        public static final ResourceKey<Registry<net.minecraft.world.item.Item>> ITEMS = Registries.ITEM;
        public static final ResourceKey<Registry<net.minecraft.world.level.block.Block>> BLOCKS =
                Registries.BLOCK;
        public static final ResourceKey<Registry<net.minecraft.world.level.material.Fluid>> FLUIDS =
                Registries.FLUID;
        public static final ResourceKey<Registry<net.minecraft.world.effect.MobEffect>> MOB_EFFECTS =
                Registries.MOB_EFFECT;
        public static final ResourceKey<Registry<net.minecraft.sounds.SoundEvent>> SOUND_EVENTS =
                Registries.SOUND_EVENT;
        public static final ResourceKey<Registry<net.minecraft.world.item.alchemy.Potion>> POTIONS =
                Registries.POTION;
        public static final ResourceKey<Registry<net.minecraft.world.entity.EntityType<?>>> ENTITY_TYPES =
                Registries.ENTITY_TYPE;
        public static final ResourceKey<Registry<net.minecraft.world.level.block.entity.BlockEntityType<?>>>
                BLOCK_ENTITY_TYPES = Registries.BLOCK_ENTITY_TYPE;
        public static final ResourceKey<Registry<net.minecraft.core.particles.ParticleType<?>>>
                PARTICLE_TYPES = Registries.PARTICLE_TYPE;
        public static final ResourceKey<Registry<net.minecraft.world.inventory.MenuType<?>>> MENU_TYPES =
                Registries.MENU;
        public static final ResourceKey<Registry<net.minecraft.world.item.crafting.RecipeType<?>>>
                RECIPE_TYPES = Registries.RECIPE_TYPE;
        public static final ResourceKey<Registry<net.minecraft.world.item.crafting.RecipeSerializer<?>>>
                RECIPE_SERIALIZERS = Registries.RECIPE_SERIALIZER;
        public static final ResourceKey<Registry<net.minecraft.world.entity.ai.attributes.Attribute>>
                ATTRIBUTES = Registries.ATTRIBUTE;
        public static final ResourceKey<Registry<net.minecraft.core.component.DataComponentType<?>>>
                DATA_COMPONENT_TYPES = Registries.DATA_COMPONENT_TYPE;
        public static final ResourceKey<Registry<net.minecraft.world.item.CreativeModeTab>>
                CREATIVE_MODE_TABS = Registries.CREATIVE_MODE_TAB;

        private Keys() {
        }
    }

    /** Read/write view of a vanilla registry. */
    private static final class VanillaBacked<V> implements IForgeRegistry<V> {

        private final Registry<V> registry;

        private VanillaBacked(Registry<V> registry) {
            this.registry = registry;
        }

        @Override
        @SuppressWarnings("unchecked")
        public ResourceKey<Registry<V>> getRegistryKey() {
            return (ResourceKey<Registry<V>>) (ResourceKey<?>) registry.key();
        }

        @Override
        public ResourceLocation getRegistryName() {
            return registry.key().location();
        }

        @Override
        public void register(String key, V value) {
            register(ResourceLocation.parse(key), value);
        }

        @Override
        public void register(ResourceLocation key, V value) {
            Registry.register(registry, key, value);
        }

        @Override
        public boolean containsKey(ResourceLocation key) {
            return registry.containsKey(key);
        }

        @Override
        public boolean containsValue(V value) {
            return registry.getKey(value) != null;
        }

        @Override
        public V getValue(ResourceLocation key) {
            return registry.get(key);
        }

        @Override
        public ResourceLocation getKey(V value) {
            return registry.getKey(value);
        }

        @Override
        public Set<ResourceLocation> getKeys() {
            return new LinkedHashSet<>(registry.keySet());
        }

        @Override
        public Collection<V> getValues() {
            java.util.List<V> values = new java.util.ArrayList<>();
            for (V value : registry) {
                values.add(value);
            }
            return values;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Set<Map.Entry<ResourceKey<V>, V>> getEntries() {
            return (Set<Map.Entry<ResourceKey<V>, V>>) (Set<?>) registry.entrySet();
        }
    }
}