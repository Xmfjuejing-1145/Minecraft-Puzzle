/*
 * Puzzle — Minecraft 1.21.1 mod loader
 * Copyright (C) 2026 OMS Work!
 * SPDX-License-Identifier: AGPL-3.0-or-later
 * WIP / experimental: this project is incomplete; do not use for daily play.
 * Commercial license: see COMMERCIAL.md.
 */
package dev.puzzle.compat;

import dev.puzzle.kernel.ClassTransformer;
import dev.puzzle.kernel.TransformPipeline;
import dev.puzzle.kernel.transform.PatchTransformer;

import java.util.ArrayList;
import java.util.List;

/**
 * Single ordered list of runtime bytecode patches. Both the game class loader and the Mixin
 * service must apply exactly the same set, so the pipeline lives here instead of being duplicated
 * at every call site.
 *
 * <p>Each patch is now an ordinary {@link PatchTransformer} (name guard + patch body), so the order
 * is explicit data rather than a hard-coded sequence of statements. {@link #apply} remains a thin
 * convenience for callers that want a one-shot transform.</p>
 */
public final class CompatPatches {

    private CompatPatches() {
    }

    /** The ordered compat stages. The loader is only captured by patches that consult it. */
    public static List<ClassTransformer> stages(ClassLoader loader) {
        List<ClassTransformer> stages = new ArrayList<>();
        stages.add(new PatchTransformer("ConfigCompat", ConfigCompat::appliesTo, ConfigCompat::patch));
        stages.add(new PatchTransformer("ServerMainCompat", ServerMainCompat::appliesTo, ServerMainCompat::patch));
        stages.add(new PatchTransformer("AutoPuzzleChatCompat", AutoPuzzleChatCompat::appliesTo,
                (n, b) -> AutoPuzzleChatCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("AutoPuzzleRenderCompat", AutoPuzzleRenderCompat::appliesTo,
                (n, b) -> AutoPuzzleRenderCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("AttachmentInterfaceCompat", AttachmentInterfaceCompat::appliesTo,
                (n, b) -> AttachmentInterfaceCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("TooltipContextCompat", TooltipContextCompat::appliesTo,
                (n, b) -> TooltipContextCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("TooltipContextLevelCompat",
                TooltipContextLevelCompat::appliesTo, TooltipContextLevelCompat::patch));
        stages.add(new PatchTransformer("MinecraftLocaleCompat",
                MinecraftLocaleCompat::appliesTo, MinecraftLocaleCompat::patch));
        stages.add(new PatchTransformer("HolderKeyCompat", HolderKeyCompat::appliesTo, HolderKeyCompat::patch));
        stages.add(new PatchTransformer("BlockEntityLenientCompat",
                BlockEntityLenientCompat::appliesTo, BlockEntityLenientCompat::patch));
        stages.add(new PatchTransformer("BlockEntityExtensionCompat",
                BlockEntityExtensionCompat::appliesTo,
                (n, b) -> BlockEntityExtensionCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("CapabilityExtensionCompat",
                CapabilityExtensionCompat::appliesTo, CapabilityExtensionCompat::patch));
        stages.add(new PatchTransformer("TickEventsCompat", TickEventsCompat::appliesTo,
                (n, b) -> TickEventsCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ItemStackCapabilityCompat",
                ItemStackCapabilityCompat::appliesTo, ItemStackCapabilityCompat::patch));
        stages.add(new PatchTransformer("BucketItemFluidCompat",
                BucketItemFluidCompat::appliesTo, BucketItemFluidCompat::patch));
        stages.add(new PatchTransformer("EntityTypeGetTagsCompat",
                EntityTypeGetTagsCompat::appliesTo, EntityTypeGetTagsCompat::patch));
        stages.add(new PatchTransformer("RegistryBootstrapCompat", RegistryBootstrapCompat::appliesTo,
                (n, b) -> RegistryBootstrapCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ArgumentTypeInfosCompat", ArgumentTypeInfosCompat::appliesTo, ArgumentTypeInfosCompat::patch));
        stages.add(new PatchTransformer("CommandRegistrationCompat",
                CommandRegistrationCompat::appliesTo, CommandRegistrationCompat::patch));
        if (Boolean.getBoolean("puzzle.debug.commands")) {
            stages.add(new PatchTransformer("BufferDebugCompat", BufferDebugCompat::appliesTo, BufferDebugCompat::patch));
        stages.add(new PatchTransformer("PacketDecodeDebugCompat",
                PacketDecodeDebugCompat::appliesTo, PacketDecodeDebugCompat::patch));
        stages.add(new PatchTransformer("IdDispatchDebugCompat",
                IdDispatchDebugCompat::appliesTo, IdDispatchDebugCompat::patch));
        }
        stages.add(new PatchTransformer("PanoramaCompat", PanoramaCompat::appliesTo, PanoramaCompat::patch));
        stages.add(new PatchTransformer("ClientTooltipCompat", ClientTooltipCompat::appliesTo,
                (n, b) -> ClientTooltipCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ParticleEventSignatureCompat",
                ParticleEventSignatureCompat::appliesTo, ParticleEventSignatureCompat::patch));
        stages.add(new PatchTransformer("MenuScreensEventCompat",
                MenuScreensEventCompat::appliesTo, MenuScreensEventCompat::patch));
        stages.add(new PatchTransformer("ClientPayloadCompat", ClientPayloadCompat::appliesTo, ClientPayloadCompat::patch));
        stages.add(new PatchTransformer("ServerPayloadCompat", ServerPayloadCompat::appliesTo,
                (n, b) -> ServerPayloadCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("GameEventCompat", GameEventCompat::appliesTo,
                (n, b) -> GameEventCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ForgePlayerEventCompat", ForgePlayerEventCompat::appliesTo,
                (n, b) -> ForgePlayerEventCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ForgeTagsUpdatedCompat", ForgeTagsUpdatedCompat::appliesTo,
                (n, b) -> ForgeTagsUpdatedCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ForgeCommandsCompat", ForgeCommandsCompat::appliesTo,
                (n, b) -> ForgeCommandsCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("C2meCompat", C2meCompat::appliesTo, C2meCompat::patch));
        stages.add(new PatchTransformer("JadeKeyCompat", JadeKeyCompat::appliesTo, JadeKeyCompat::patch));
        stages.add(new PatchTransformer("JadeThemeCompat", JadeThemeCompat::appliesTo, JadeThemeCompat::patch));
        stages.add(new PatchTransformer("VisibilityCompat", VisibilityCompat::appliesTo, VisibilityCompat::patch));
        stages.add(new PatchTransformer("ShaderInstanceCompat", ShaderInstanceCompat::appliesTo, ShaderInstanceCompat::patch));
        stages.add(new PatchTransformer("GlShaderSourceCompat", GlShaderSourceCompat::appliesTo, GlShaderSourceCompat::patch));
        stages.add(new PatchTransformer("OwoMainCompat", OwoMainCompat::appliesTo, OwoMainCompat::patch));
        stages.add(new PatchTransformer("OwoComponentCompat", OwoComponentCompat::appliesTo, OwoComponentCompat::patch));
        stages.add(new PatchTransformer("LithiumCompat", LithiumCompat::appliesTo, LithiumCompat::patch));
        stages.add(new PatchTransformer("ConfigSpecCompat", ConfigSpecCompat::appliesTo, ConfigSpecCompat::patch));
        stages.add(new PatchTransformer("CreativeTabsCompat", CreativeTabsCompat::appliesTo, CreativeTabsCompat::patch));
        stages.add(new PatchTransformer("RegistryLateCompat", RegistryLateCompat::appliesTo,
                (n, b) -> RegistryLateCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("FireBlockCompat", FireBlockCompat::appliesTo,
                (n, b) -> FireBlockCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ResourceConditionsCompat", ResourceConditionsCompat::appliesTo, ResourceConditionsCompat::patch));
        stages.add(new PatchTransformer("MixinInterfaceInjection", MixinInterfaceInjection::appliesTo, MixinInterfaceInjection::patch));
        stages.add(new PatchTransformer("MixinAccessorInjection", MixinAccessorInjection::appliesTo, MixinAccessorInjection::patch));
        stages.add(new PatchTransformer("MixinStubCompat", MixinStubCompat::staticAppliesTo, MixinStubCompat::patch));
        stages.add(new PatchTransformer("StaticAccessorCompat", StaticAccessorCompat::appliesTo, StaticAccessorCompat::patch));
        stages.add(new PatchTransformer("BlockEntityTypeNullCompat", BlockEntityTypeNullCompat::appliesTo, BlockEntityTypeNullCompat::patch));
        stages.add(new PatchTransformer("ItemPropertiesComponentCompat",
                ItemPropertiesComponentCompat::appliesTo, ItemPropertiesComponentCompat::transform));
        stages.add(new PatchTransformer("ItemCodecCompat", ItemCodecCompat::appliesTo, ItemCodecCompat::patch));
        stages.add(new PatchTransformer("EntityDataSerializerCompat", EntityDataSerializerCompat::appliesTo, EntityDataSerializerCompat::patch));
        stages.add(new PatchTransformer("ItemStackEnchantmentsCompat",
                ItemStackEnchantmentsCompat::appliesTo, ItemStackEnchantmentsCompat::patch));
        stages.add(new PatchTransformer("NeoForgeVanillaMembersCompat",
                NeoForgeVanillaMembersCompat::appliesTo, NeoForgeVanillaMembersCompat::patch));
        stages.add(new PatchTransformer("BlockNeverAccessCompat",
                BlockNeverAccessCompat::appliesTo, BlockNeverAccessCompat::patch));
        stages.add(new PatchTransformer("ItemFieldAccessCompat",
                ItemFieldAccessCompat::appliesTo, ItemFieldAccessCompat::patch));
        stages.add(new PatchTransformer("NeoForgeFinalFieldCompat",
                NeoForgeFinalFieldCompat::appliesTo, NeoForgeFinalFieldCompat::patch));
        stages.add(new PatchTransformer("SlimeGoalAccessCompat",
                SlimeGoalAccessCompat::appliesTo, SlimeGoalAccessCompat::patch));
        stages.add(new PatchTransformer("FabricGameRuleKeyCompat",
                FabricGameRuleKeyCompat::appliesTo, FabricGameRuleKeyCompat::patch));
        stages.add(new PatchTransformer("FabricGameRulesAccessorCompat",
                FabricGameRulesAccessorCompat::appliesTo, FabricGameRulesAccessorCompat::patch));
        stages.add(new PatchTransformer("FabricGameRulesExtraCompat",
                FabricGameRulesExtraCompat::appliesTo, FabricGameRulesExtraCompat::patch));
        stages.add(new PatchTransformer("GrassColorModifierCompat",
                GrassColorModifierCompat::appliesTo, GrassColorModifierCompat::patch));
        stages.add(new PatchTransformer("CcaContainerCompat",
                CcaContainerCompat::appliesTo, CcaContainerCompat::patch));
        stages.add(new PatchTransformer("EntityCcaPacketCompat",
                EntityCcaPacketCompat::appliesTo, (n, b) -> EntityCcaPacketCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ArgumentTypeLookupCompat",
                ArgumentTypeLookupCompat::appliesTo, ArgumentTypeLookupCompat::patch));
        stages.add(new PatchTransformer("ItemStackNullGuardCompat",
                ItemStackNullGuardCompat::appliesTo, ItemStackNullGuardCompat::patch));
        stages.add(new PatchTransformer("CreativeTabNullItemCompat",
                CreativeTabNullItemCompat::appliesTo, CreativeTabNullItemCompat::patch));
        stages.add(new PatchTransformer("CreativeTabDuplicateCompat",
                CreativeTabDuplicateCompat::appliesTo, CreativeTabDuplicateCompat::patch));
        stages.add(new PatchTransformer("CreativeTabIconCompat",
                CreativeTabIconCompat::appliesTo, CreativeTabIconCompat::patch));
        stages.add(new PatchTransformer("BlockEntityTypeAddSupportedCompat",
                BlockEntityTypeAddSupportedCompat::appliesTo,
                BlockEntityTypeAddSupportedCompat::patch));
        stages.add(new PatchTransformer("BlockAsItemCompat",
                BlockAsItemCompat::appliesTo, BlockAsItemCompat::patch));
        stages.add(new PatchTransformer("BlockItemByBlockCompat",
                BlockItemByBlockCompat::appliesTo, BlockItemByBlockCompat::patch));
        stages.add(new PatchTransformer("BlockItemBlockCompat",
                BlockItemBlockCompat::appliesTo, BlockItemBlockCompat::patch));
        stages.add(new PatchTransformer("PlayerInteractEventCompat",
                PlayerInteractEventCompat::appliesTo, PlayerInteractEventCompat::patch));
        stages.add(new PatchTransformer("ReloadManagerCompat", ReloadManagerCompat::appliesTo, ReloadManagerCompat::patch));
        stages.add(new PatchTransformer("ResourceFallbackCompat", ResourceFallbackCompat::appliesTo, ResourceFallbackCompat::patch));
        stages.add(new PatchTransformer("FileUtilCompat", FileUtilCompat::appliesTo, FileUtilCompat::patch));
        stages.add(new PatchTransformer("EntityPersistentDataCompat", EntityPersistentDataCompat::appliesTo, EntityPersistentDataCompat::patch));
        stages.add(new PatchTransformer("EntityFluidHeightCompat", EntityFluidHeightCompat::appliesTo, EntityFluidHeightCompat::patch));
        stages.add(new PatchTransformer("RegistryIdCompat", RegistryIdCompat::appliesTo, RegistryIdCompat::patch));
        stages.add(new PatchTransformer("TagEntryIdCompat", TagEntryIdCompat::appliesTo, TagEntryIdCompat::patch));
        stages.add(new PatchTransformer("MinecraftCtorCompat", MinecraftCtorCompat::appliesTo, MinecraftCtorCompat::patch));
        stages.add(new PatchTransformer("EntityRendererGuardCompat",
                EntityRendererGuardCompat::appliesTo, EntityRendererGuardCompat::patch));
        stages.add(new PatchTransformer("CreativeTabCompat",
                CreativeTabCompat::appliesTo, (n, b) -> CreativeTabCompat.patch(n, b, loader)));
        // FoodPropertiesCompat is parked: its injected method triggers ClassFormatError on some JVMs.
        // NeoForge's effect(Supplier, float) overload is instead covered by the shim when needed.
        stages.add(new PatchTransformer("RecipeBookSettingsCompat",
                RecipeBookSettingsCompat::appliesTo, (n, b) -> RecipeBookSettingsCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("VoiceChatCompat", VoiceChatCompat::appliesTo,
                (n, b) -> VoiceChatCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("MoonlightCompat", MoonlightCompat::appliesTo, MoonlightCompat::patch));
        stages.add(new PatchTransformer("MoonlightRegistryCompat", MoonlightRegistryCompat::appliesTo, MoonlightRegistryCompat::patch));
        stages.add(new PatchTransformer("MoonlightQueueCompat", MoonlightQueueCompat::appliesTo, MoonlightQueueCompat::patch));
        stages.add(new PatchTransformer("DynamicRegistriesCompat", DynamicRegistriesCompat::appliesTo, DynamicRegistriesCompat::patch));
        stages.add(new PatchTransformer("RecipeSerializerCompat", RecipeSerializerCompat::appliesTo, RecipeSerializerCompat::patch));
        stages.add(new PatchTransformer("CreateSequencedRecipeCompat",
                CreateSequencedRecipeCompat::appliesTo, CreateSequencedRecipeCompat::patch));

        stages.add(new PatchTransformer("BlockHolderCompat", BlockHolderCompat::appliesTo, BlockHolderCompat::patch));
        stages.add(new PatchTransformer("RendererAccessCompat", RendererAccessCompat::appliesTo, RendererAccessCompat::patch));
        stages.add(new PatchTransformer("FinalRemovalCompat", FinalRemovalCompat::appliesTo, FinalRemovalCompat::patch));
        stages.add(new PatchTransformer("CreativeModeTabBuilderCompat", CreativeModeTabBuilderCompat::appliesTo, CreativeModeTabBuilderCompat::patch));
        stages.add(new PatchTransformer("TagFactoryCompat", TagFactoryCompat::appliesTo, TagFactoryCompat::patch));
        stages.add(new PatchTransformer("RecipePatternCompat", RecipePatternCompat::appliesTo, RecipePatternCompat::patch));
        stages.add(new PatchTransformer("ResourceLocationCompat", ResourceLocationCompat::appliesTo, ResourceLocationCompat::patch));
        stages.add(new PatchTransformer("ItemLegacyFoodCompat", ItemLegacyFoodCompat::appliesTo, ItemLegacyFoodCompat::patch));
        stages.add(new PatchTransformer("DfuCompat", DfuCompat::appliesTo, DfuCompat::patch));
        stages.add(new PatchTransformer("FeatureFlagCompat", FeatureFlagCompat::appliesTo, FeatureFlagCompat::patch));
        stages.add(new PatchTransformer("ModMenuCompat", ModMenuCompat::appliesTo, ModMenuCompat::patch));
        stages.add(new PatchTransformer("MaLiLibDataGenCompat", MaLiLibDataGenCompat::appliesTo, MaLiLibDataGenCompat::patch));
        stages.add(new PatchTransformer("CatnipCompat", CatnipCompat::appliesTo, CatnipCompat::patch));
        stages.add(new PatchTransformer("GlitchCoreCompat", GlitchCoreCompat::appliesTo, GlitchCoreCompat::patch));
        stages.add(new PatchTransformer("VeilCompat", VeilCompat::appliesTo, VeilCompat::patch));
        stages.add(new PatchTransformer("VeilCodecReloadCompat",
                VeilCodecReloadCompat::appliesTo, VeilCodecReloadCompat::patch));
        stages.add(new PatchTransformer("KeyMappingCompat", KeyMappingCompat::appliesTo, KeyMappingCompat::patch));
        stages.add(new PatchTransformer("KotlinContextCompat", KotlinContextCompat::appliesTo, KotlinContextCompat::patch));
        stages.add(new PatchTransformer("EmptyLoadContextCompat", EmptyLoadContextCompat::appliesTo, EmptyLoadContextCompat::patch));
        stages.add(new PatchTransformer("EntityTypeBuilderCompat", EntityTypeBuilderCompat::appliesTo, EntityTypeBuilderCompat::patch));
        stages.add(new PatchTransformer("NamespacedSchemaCompat", NamespacedSchemaCompat::appliesTo, NamespacedSchemaCompat::patch));
        stages.add(new PatchTransformer("DefaultAttributesCompat", DefaultAttributesCompat::appliesTo, DefaultAttributesCompat::patch));
        stages.add(new PatchTransformer("MappedRegistryFreezeCompat", MappedRegistryFreezeCompat::appliesTo, MappedRegistryFreezeCompat::patch));
        stages.add(new PatchTransformer("BlockEntityRenderersCompat", BlockEntityRenderersCompat::appliesTo, BlockEntityRenderersCompat::patch));
        stages.add(new PatchTransformer("EntityRenderersCompat", EntityRenderersCompat::appliesTo, EntityRenderersCompat::patch));
        stages.add(new PatchTransformer("MinecraftTickCompat", MinecraftTickCompat::appliesTo, MinecraftTickCompat::patch));
        stages.add(new PatchTransformer("ServerLifecycleBridge", ServerLifecycleBridge::appliesTo, ServerLifecycleBridge::patch));
        stages.add(new PatchTransformer("PayloadCodecCompat", PayloadCodecCompat::appliesTo, PayloadCodecCompat::patch));
        stages.add(new PatchTransformer("CreativeTabsPagingCompat", CreativeTabsPagingCompat::appliesTo, CreativeTabsPagingCompat::patch));
        stages.add(new PatchTransformer("ConditionalOpsCompat", ConditionalOpsCompat::appliesTo, ConditionalOpsCompat::patch));
        stages.add(new PatchTransformer("RecipeTypeCompat", RecipeTypeCompat::appliesTo, RecipeTypeCompat::patch));
        stages.add(new PatchTransformer("LegacyAccessCompat", LegacyAccessCompat::appliesTo,
                LegacyAccessCompat::patch));
        stages.add(new PatchTransformer("RegistryCallbackCompat", RegistryCallbackCompat::appliesTo,
                RegistryCallbackCompat::patch));
        stages.add(new PatchTransformer("PackRepositoryAccessorCompat", PackRepositoryAccessorCompat::appliesTo,
                (n, b) -> PackRepositoryAccessorCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("GeckoLibClientCompat", GeckoLibClientCompat::appliesTo, GeckoLibClientCompat::patch));
        stages.add(new PatchTransformer("SheetsCompat", SheetsCompat::appliesTo, SheetsCompat::patch));
        stages.add(new PatchTransformer("DataComponentCompat", DataComponentCompat::appliesTo,
                DataComponentCompat::patch));
        stages.add(new PatchTransformer("ItemDisplayParametersCompat", ItemDisplayParametersCompat::appliesTo, ItemDisplayParametersCompat::patch));
        stages.add(new PatchTransformer("CriteriaTriggersCompat", CriteriaTriggersCompat::appliesTo,
                (n, b) -> CriteriaTriggersCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("EntityModelSetCompat", EntityModelSetCompat::appliesTo,
                (n, b) -> EntityModelSetCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("LayerDefinitionsCompat", LayerDefinitionsCompat::appliesTo,
                (n, b) -> LayerDefinitionsCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ModelPartCompat", ModelPartCompat::appliesTo,
                ModelPartCompat::patch));
        stages.add(new PatchTransformer("FlowerPotCompat", FlowerPotCompat::appliesTo,
                FlowerPotCompat::patch));
        stages.add(new PatchTransformer("CreativeTabBuilderCompat", CreativeTabBuilderCompat::appliesTo,
                CreativeTabBuilderCompat::patch));
        stages.add(new PatchTransformer("TabContentsAcceptCompat", TabContentsAcceptCompat::appliesTo,
                TabContentsAcceptCompat::patch));
        stages.add(new PatchTransformer("PlayerAbilityViewCompat",
                PlayerAbilityViewCompat::appliesTo, PlayerAbilityViewCompat::patch));
        stages.add(new PatchTransformer("MinecraftTaskDrainCompat",
                MinecraftTaskDrainCompat::appliesTo, MinecraftTaskDrainCompat::patch));
        stages.add(new PatchTransformer("WorldLoadDebugCompat",
                WorldLoadDebugCompat::appliesTo, WorldLoadDebugCompat::patch));
        stages.add(new PatchTransformer("PackRepositoryCompat",
                PackRepositoryCompat::appliesTo, (n, b) -> PackRepositoryCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("PolymorphCompat",
                PolymorphCompat::appliesTo, PolymorphCompat::patch));
        stages.add(new PatchTransformer("ShapeShifterCompat",
                ShapeShifterCompat::appliesTo, ShapeShifterCompat::patch));
        stages.add(new PatchTransformer("VertexFormatElementCompat",
                VertexFormatElementCompat::appliesTo, VertexFormatElementCompat::patch));
        stages.add(new PatchTransformer("BlockColorsCompat",
                BlockColorsCompat::appliesTo, BlockColorsCompat::patch));
        stages.add(new PatchTransformer("KeyBindingCompat",
                KeyBindingCompat::appliesTo, KeyBindingCompat::patch));
        stages.add(new PatchTransformer("GuiHeightsCompat",
                GuiHeightsCompat::appliesTo, GuiHeightsCompat::patch));
        stages.add(new PatchTransformer("ParticleEngineCompat",
                ParticleEngineCompat::appliesTo, ParticleEngineCompat::patch));
        stages.add(new PatchTransformer("RenderTargetStencilCompat",
                RenderTargetStencilCompat::appliesTo,
                (n, b) -> RenderTargetStencilCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("OwoBuilderCompat",
                OwoBuilderCompat::appliesTo,
                (n, b) -> OwoBuilderCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("SavedDataFactoryCompat",
                SavedDataFactoryCompat::appliesTo, SavedDataFactoryCompat::patch));
        stages.add(new PatchTransformer("BlockStateIdsCompat",
                BlockStateIdsCompat::appliesTo,
                (n, b) -> BlockStateIdsCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("AttributeMixinCompat",
                AttributeMixinCompat::appliesTo,
                (n, b) -> AttributeMixinCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("HolderDataMapCompat",
                HolderDataMapCompat::appliesTo, HolderDataMapCompat::patch));
        stages.add(new PatchTransformer("CuriosCompat",
                CuriosCompat::appliesTo, CuriosCompat::patch));
        stages.add(new PatchTransformer("CreativeTabOutputCompat",
                CreativeTabOutputCompat::appliesTo, CreativeTabOutputCompat::patch));
        stages.add(new PatchTransformer("DimensionDataStorageCompat",
                DimensionDataStorageCompat::appliesTo, DimensionDataStorageCompat::patch));
        stages.add(new PatchTransformer("AbstractContainerScreenCompat",
                AbstractContainerScreenCompat::appliesTo, AbstractContainerScreenCompat::patch));
        stages.add(new PatchTransformer("RecipeBookCategoriesCompat",
                RecipeBookCategoriesCompat::appliesTo, RecipeBookCategoriesCompat::patch));
        stages.add(new PatchTransformer("DataFixerLogCompat",
                DataFixerLogCompat::appliesTo, (n, b) -> DataFixerLogCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("MissingTagWarningCompat",
                MissingTagWarningCompat::appliesTo, MissingTagWarningCompat::patch));
        stages.add(new PatchTransformer("PoiTypeCompat",
                PoiTypeCompat::appliesTo, PoiTypeCompat::patch));
        stages.add(new PatchTransformer("FabricWorldChangeCompat",
                FabricWorldChangeCompat::appliesTo, (n, b) -> FabricWorldChangeCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("OffscreenWindowCompat",
                OffscreenWindowCompat::appliesTo, (n, b) -> OffscreenWindowCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ModelRotationCompat",
                ModelRotationCompat::appliesTo, (n, b) -> ModelRotationCompat.patch(n, b, loader)));
        stages.add(new PatchTransformer("ReloadListenerContextCompat",
                ReloadListenerContextCompat::appliesTo, ReloadListenerContextCompat::patch));
        return stages;
    }

    /** Apply the full compat pipeline in one shot (used by the Mixin service). */
    public static byte[] apply(String name, byte[] bytes, ClassLoader loader) {
        return new TransformPipeline(stages(loader)).apply(name, bytes);
    }
}
