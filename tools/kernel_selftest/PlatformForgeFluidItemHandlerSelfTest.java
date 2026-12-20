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
import com.mojang.authlib.GameProfile;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.SharedConstants;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.TickRateManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.impl.CapabilityAttachBridge;
import dev.puzzle.platform.forge.family.attachment.AttachmentService;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.EmptyEnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidActionResult;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.fluids.capability.wrappers.BlockFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

public final class PlatformForgeFluidItemHandlerSelfTest {

    private static int passed;
    private static int failed;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failed++;
            System.out.println("  FAIL " + name);
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("[platform-forge-fluid-item-handler] Forge fluid/item handler self-test");

        // Vanilla registries are not populated in the standalone harness; detect the game
        // version and bootstrap so Fluids.WATER / LAVA and BuiltInRegistries.FLUID resolve.
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();

        verifyFluidStack();
        verifyFluidType();
        verifyFluidTank();
        verifyFluidUtil();
        verifyFluidContainerActions();
        verifyItemStackHandler();
        verifyItemHandlerHelper();
        verifyEnergyStorage();
        verifyCapabilityWiring();
        verifyInventoryWrappers();
        verifyWorldFluidLookup();
        verifyInvWrapperNbt();
        verifyPlayerMainInvBroadcast();
        verifyPlayerAutoAttach();
        verifyOverflowDrop();
        verifyFluidPlacePickupGuards();

        System.out.println("[platform-forge-fluid-item-handler] " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ===================== A. FluidStack =====================

    private static void verifyFluidStack() {
        check("EMPTY is empty", FluidStack.EMPTY.isEmpty());
        check("EMPTY amount is 0", FluidStack.EMPTY.getAmount() == 0);
        check("EMPTY normalizes fluid", FluidStack.EMPTY.getFluid() == Fluids.EMPTY);

        FluidStack water = new FluidStack(Fluids.WATER, 100);
        check("fresh stack not empty", !water.isEmpty());
        check("fresh stack amount 100", water.getAmount() == 100);
        check("fresh stack fluid WATER", water.getFluid() == Fluids.WATER);

        water.grow(50);
        check("grow adds amount", water.getAmount() == 150);
        water.shrink(70);
        check("shrink subtracts amount", water.getAmount() == 80);
        water.setAmount(40);
        check("setAmount replaces amount", water.getAmount() == 40);

        FluidStack zero = new FluidStack(Fluids.WATER, 0);
        check("non-positive amount normalizes to empty", zero.isEmpty());

        FluidStack copy = water.copy();
        check("copy has same amount", copy.getAmount() == water.getAmount());
        copy.grow(100);
        check("copy mutation does not touch original", water.getAmount() == 40);
        check("copy of empty is EMPTY", FluidStack.EMPTY.copy() == FluidStack.EMPTY);

        FluidStack other = new FluidStack(Fluids.WATER, 40);
        check("isFluidEqual ignores amount", water.isFluidEqual(other));
        check("equals requires same amount", water.equals(other));
        FluidStack bigger = new FluidStack(Fluids.WATER, 80);
        check("equals rejects different amount", !water.equals(bigger));
        check("isFluidStackIdentical matches exact amount", water.isFluidStackIdentical(other));
        check("isFluidStackIdentical rejects amount diff", !water.isFluidStackIdentical(bigger));
        check("containsFluid within amount", water.containsFluid(new FluidStack(Fluids.WATER, 30)));
        check("containsFluid rejects over amount", !water.containsFluid(new FluidStack(Fluids.WATER, 60)));

        FluidStack lava = new FluidStack(Fluids.LAVA, 40);
        check("different fluid not equal", !water.isFluidEqual(lava));
        check("fluid tags equal when both untagged",
                FluidStack.areFluidStackTagsEqual(water, other));

        CompoundTag tag = new CompoundTag();
        tag.putString("owner", "probe");
        CompoundTag child = new CompoundTag();
        child.putString("owner", "probe");
        tag.put("child", child);
        FluidStack tagged = new FluidStack(Fluids.WATER, 40, tag);
        check("tag retained", tagged.hasTag() && "probe".equals(tagged.getTag().getString("owner")));
        check("child tag accessor", "probe".equals(tagged.getChildTag("child").getString("owner")));
        check("or-create child tag", "probe".equals(tagged.getOrCreateChildTag("child").getString("owner")));
        FluidStack taggedCopy = tagged.copy();
        check("deep copy carries tag", taggedCopy.getTag().getString("owner").equals("probe"));
        taggedCopy.getOrCreateTag().putString("owner", "changed");
        check("deep copy tag is independent", tagged.getTag().getString("owner").equals("probe"));
        check("tagged vs untagged not tag-equal", !FluidStack.areFluidStackTagsEqual(tagged, water));

        CompoundTag nbt = new CompoundTag();
        tagged.writeToNBT(nbt);
        FluidStack restored = FluidStack.loadFluidStackFromNBT(nbt);
        check("NBT round-trip fluid matches", restored.getFluid() == Fluids.WATER);
        check("NBT round-trip amount matches", restored.getAmount() == 40);
        check("NBT round-trip tag matches", restored.getTag().getString("owner").equals("probe"));
        check("NBT round-trip equals original", restored.equals(tagged));
    }

    // ===================== B. FluidType =====================

    private static void verifyFluidType() {
        check("BUCKET_VOLUME is 1000", FluidType.BUCKET_VOLUME == 1000);

        FluidType custom = new FluidType(FluidType.Properties.create()
                .descriptionId("fluid.test.water")
                .lightLevel(12)
                .density(800)
                .temperature(310)
                .viscosity(1200)
                .rarity(net.minecraft.world.item.Rarity.RARE));
        check("type descriptionId", "fluid.test.water".equals(custom.getDescriptionId()));
        check("type lightLevel", custom.getLightLevel() == 12);
        check("type density", custom.getDensity() == 800);
        check("type temperature", custom.getTemperature() == 310);
        check("type viscosity", custom.getViscosity() == 1200);
        check("type rarity", custom.getRarity() == net.minecraft.world.item.Rarity.RARE);

        FluidType defaults = new FluidType(FluidType.Properties.create());
        check("default density 1000", defaults.getDensity() == 1000);
        check("default temperature 300", defaults.getTemperature() == 300);
        check("default viscosity 1000", defaults.getViscosity() == 1000);
        check("fluid-stack getter delegates to type",
                "fluid.test.water".equals(custom.getDescriptionId(new FluidStack(Fluids.WATER, 1))));
    }

    // ===================== C. FluidTank =====================

    private static void verifyFluidTank() {
        FluidTank tank = new FluidTank(1000);
        check("tank starts empty", tank.isEmpty());
        check("tank full space", tank.getSpace() == 1000);
        check("tank capacity", tank.getCapacity() == 1000);
        check("tank one tank", tank.getTanks() == 1);

        int simulated = tank.fill(new FluidStack(Fluids.WATER, 500), IFluidHandler.FluidAction.SIMULATE);
        check("simulated fill reports 500", simulated == 500);
        check("simulated fill does not mutate", tank.getFluidAmount() == 0);

        int filled = tank.fill(new FluidStack(Fluids.WATER, 500), IFluidHandler.FluidAction.EXECUTE);
        check("executed fill reports 500", filled == 500);
        check("executed fill stores 500", tank.getFluidAmount() == 500);
        check("space after fill", tank.getSpace() == 500);

        int rejected = tank.fill(new FluidStack(Fluids.LAVA, 200), IFluidHandler.FluidAction.EXECUTE);
        check("different fluid rejected", rejected == 0);
        check("rejected fill keeps water", tank.getFluidAmount() == 500);

        int over = tank.fill(new FluidStack(Fluids.WATER, 600), IFluidHandler.FluidAction.EXECUTE);
        check("over-capacity fill accepts only space", over == 500);
        check("tank now full", tank.getFluidAmount() == 1000 && tank.getSpace() == 0);

        FluidStack drainedSim = tank.drain(200, IFluidHandler.FluidAction.SIMULATE);
        check("simulated drain reports 200", drainedSim.getAmount() == 200);
        check("simulated drain does not mutate", tank.getFluidAmount() == 1000);

        FluidStack drained = tank.drain(200, IFluidHandler.FluidAction.EXECUTE);
        check("executed drain reports 200", drained.getAmount() == 200);
        check("executed drain stores 800", tank.getFluidAmount() == 800);

        FluidStack mismatch = tank.drain(new FluidStack(Fluids.LAVA, 100), IFluidHandler.FluidAction.EXECUTE);
        check("drain by mismatching fluid is empty", mismatch.isEmpty());

        FluidTank lavaOnly = new FluidTank(1000, stack -> stack.getFluid() == Fluids.LAVA);
        check("validator rejects disallowed fluid",
                lavaOnly.fill(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.EXECUTE) == 0);
        check("validator accepts allowed fluid",
                lavaOnly.fill(new FluidStack(Fluids.LAVA, 100), IFluidHandler.FluidAction.EXECUTE) == 100);

        CompoundTag tankNbt = tank.writeToNBT(new CompoundTag());
        FluidTank restored = new FluidTank(1000).readFromNBT(tankNbt);
        check("tank NBT round-trip amount", restored.getFluidAmount() == 800);
        check("tank NBT round-trip fluid", restored.getFluid().getFluid() == Fluids.WATER);
    }

    // ===================== D. FluidUtil =====================

    private static void verifyFluidUtil() {
        FluidTank source = new FluidTank(1000);
        source.fill(new FluidStack(Fluids.WATER, 800), IFluidHandler.FluidAction.EXECUTE);
        FluidTank dest = new FluidTank(1000);

        FluidStack transferred = FluidUtil.tryFluidTransfer(source, dest, 600, true);
        check("transfer reports 600", transferred.getAmount() == 600);
        check("source drained to 200", source.getFluidAmount() == 200);
        check("dest filled to 600", dest.getFluidAmount() == 600);

        int beforeSource = source.getFluidAmount();
        int beforeDest = dest.getFluidAmount();
        FluidStack simulated = FluidUtil.tryFluidTransfer(source, dest, 500, false);
        check("simulate transfer reports feasible amount", simulated.getAmount() == 200);
        check("simulate leaves source unchanged", source.getFluidAmount() == beforeSource);
        check("simulate leaves dest unchanged", dest.getFluidAmount() == beforeDest);

        FluidStack byResource = FluidUtil.tryFluidTransfer(source, dest, new FluidStack(Fluids.WATER, 150), true);
        check("resource transfer reports 150", byResource.getAmount() == 150);
        check("source drained by resource", source.getFluidAmount() == 50);
        check("dest filled by resource", dest.getFluidAmount() == 750);

        check("bare stack holds no fluid", FluidUtil.getFluidContained(new ItemStack(Items.BUCKET)).isEmpty());
        check("filled bucket placeholder non-empty",
                !FluidUtil.getFilledBucket(new FluidStack(Fluids.WATER, 1000)).isEmpty());
        check("empty fluid bucket is empty", FluidUtil.getFilledBucket(FluidStack.EMPTY).isEmpty());
    }

    // ===================== E. ItemStackHandler =====================

    private static void verifyItemStackHandler() {
        ItemStackHandler handler = new ItemStackHandler(3);
        check("handler slot count", handler.getSlots() == 3);
        check("default slot limit 64", handler.getSlotLimit(0) == 64);

        ItemStack dirt = new ItemStack(Items.DIRT, 64);
        ItemStack remainderSim = handler.insertItem(0, dirt, true);
        // Simulate reports the hypothetical leftover: 64 fit, so nothing remains; the slot itself
        // must stay untouched.
        check("simulated insert reports full fit", remainderSim.getCount() == 0);
        check("simulated insert leaves slot empty", handler.getStackInSlot(0).isEmpty());

        ItemStack remainder = handler.insertItem(0, dirt, false);
        check("executed insert accepts full stack", remainder.isEmpty());
        check("slot 0 holds 64", handler.getStackInSlot(0).getCount() == 64);

        ItemStack overflow = handler.insertItem(0, new ItemStack(Items.DIRT, 64), false);
        check("full slot returns remainder", overflow.getCount() == 64);

        ItemStack otherItem = handler.insertItem(1, new ItemStack(Items.STONE, 16), false);
        check("second slot accepts stone", otherItem.isEmpty());
        ItemStack mixed = handler.insertItem(1, new ItemStack(Items.DIRT, 16), false);
        check("occupied slot rejects different item", mixed.getCount() == 16);

        ItemStack extractedSim = handler.extractItem(0, 32, true);
        check("simulated extract reports 32", extractedSim.getCount() == 32);
        check("simulated extract leaves count", handler.getStackInSlot(0).getCount() == 64);

        ItemStack extracted = handler.extractItem(0, 32, false);
        check("executed extract reports 32", extracted.getCount() == 32);
        check("executed extract leaves 32", handler.getStackInSlot(0).getCount() == 32);

        handler.setStackInSlot(2, new ItemStack(Items.STONE, 10));
        check("direct slot write reflects", handler.getStackInSlot(2).getCount() == 10);

        ItemStack empty = handler.extractItem(2, 100, false);
        check("extract beyond count empties slot", empty.getCount() == 10 && handler.getStackInSlot(2).isEmpty());

        // Real registry provider so ItemStack.parseOptional resolves vanilla items and components.
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        CompoundTag nbt = handler.serializeNBT(registries);
        check("NBT records item list", nbt.contains("Items"));
        ItemStackHandler restored = new ItemStackHandler(3);
        restored.deserializeNBT(registries, nbt);
        check("NBT restore keeps slot count", restored.getSlots() == 3);
        check("NBT restore keeps slot 0 item", restored.getStackInSlot(0).is(Items.DIRT));
        check("NBT restore keeps slot 0 count", restored.getStackInSlot(0).getCount() == 32);
        check("NBT restore keeps slot 1 item", restored.getStackInSlot(1).is(Items.STONE));
        check("NBT restore keeps slot 1 count", restored.getStackInSlot(1).getCount() == 16);
        check("NBT restore leaves empty slot 2 empty", restored.getStackInSlot(2).isEmpty());

        // Slots absent from the saved snapshot must come back empty: no stale stacks linger.
        ItemStackHandler stale = new ItemStackHandler(3);
        stale.setStackInSlot(2, new ItemStack(Items.STONE, 5));
        stale.deserializeNBT(registries, nbt);
        check("NBT restore clears stale slot 2", stale.getStackInSlot(2).isEmpty());

        // Round-trip a stack carrying a data component (damaged tool-like stack) and keep identity.
        ItemStackHandler components = new ItemStackHandler(1);
        ItemStack damaged = new ItemStack(Items.STONE, 7);
        damaged.set(net.minecraft.core.component.DataComponents.DAMAGE, 3);
        components.setStackInSlot(0, damaged);
        CompoundTag componentNbt = components.serializeNBT(registries);
        ItemStackHandler componentsBack = new ItemStackHandler(1);
        componentsBack.deserializeNBT(registries, componentNbt);
        ItemStack back = componentsBack.getStackInSlot(0);
        check("component stack round-trips item", back.is(Items.STONE));
        check("component stack round-trips count", back.getCount() == 7);
        check("component stack round-trips component",
                back.has(net.minecraft.core.component.DataComponents.DAMAGE));
        check("component stack round-trips component value",
                back.get(net.minecraft.core.component.DataComponents.DAMAGE) == 3);
    }

    // ===================== F. ItemHandlerHelper =====================

    private static void verifyItemHandlerHelper() {
        ItemStackHandler handler = new ItemStackHandler(3);
        ItemStack leftover = ItemHandlerHelper.insertItem(handler, new ItemStack(Items.DIRT, 64), false);
        check("helper insert fills first slot", leftover.isEmpty());
        check("helper insert leaves no leftover in slot", handler.getStackInSlot(0).getCount() == 64);

        ItemStack a = new ItemStack(Items.DIRT, 10);
        ItemStack b = new ItemStack(Items.DIRT, 20);
        ItemStack c = new ItemStack(Items.STONE, 10);
        check("same stacks stackable", ItemHandlerHelper.canItemStacksStack(a, b));
        check("different items not stackable", !ItemHandlerHelper.canItemStacksStack(a, c));

        ItemStack copied = ItemHandlerHelper.copyStackWithSize(a, 32);
        check("copyWithSize sets count", copied.getCount() == 32 && copied.getItem() == Items.DIRT);

        ItemStackHandler emptyHandler = new ItemStackHandler(2);
        check("empty inventory redstone 0", ItemHandlerHelper.calcRedstoneFromInventory(emptyHandler) == 0);
        emptyHandler.insertItem(0, new ItemStack(Items.DIRT, 64), false);
        check("populated inventory redstone > 0", ItemHandlerHelper.calcRedstoneFromInventory(emptyHandler) > 0);
    }

    // ===================== D2. Container ↔ tank actions =====================

    private static void verifyFluidContainerActions() {
        // tryEmptyContainer: drain the held container into a destination tank.
        FluidTank bucketTank = new FluidTank(1000);
        bucketTank.fill(new FluidStack(Fluids.WATER, 400), IFluidHandler.FluidAction.EXECUTE);
        ItemStack bucket = new ItemStack(Items.BUCKET);
        AttachCapabilitiesEvent<ItemStack> emptyEvent =
                new AttachCapabilitiesEvent<>(ItemStack.class, bucket);
        TestItemFluidHandler bucketHandler = new TestItemFluidHandler(bucket, bucketTank);
        emptyEvent.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "bucket"),
                new SimpleItemProvider(bucketHandler));
        FluidTank dest = new FluidTank(1000);

        FluidActionResult emptied = FluidUtil.tryEmptyContainer(bucket, dest, 1000, null, true);
        check("empty container succeeds", emptied.isSuccess());
        check("empty container fills destination", dest.getFluidAmount() == 400);
        check("empty container drains source", bucketTank.getFluidAmount() == 0);

        // Simulation: neither side mutates.
        FluidTank bucketTank2 = new FluidTank(1000);
        bucketTank2.fill(new FluidStack(Fluids.WATER, 300), IFluidHandler.FluidAction.EXECUTE);
        ItemStack bucket2 = new ItemStack(Items.BUCKET);
        AttachCapabilitiesEvent<ItemStack> simEvent =
                new AttachCapabilitiesEvent<>(ItemStack.class, bucket2);
        TestItemFluidHandler bucketHandler2 = new TestItemFluidHandler(bucket2, bucketTank2);
        simEvent.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "bucket2"),
                new SimpleItemProvider(bucketHandler2));
        FluidTank dest2 = new FluidTank(1000);

        FluidActionResult emptySim = FluidUtil.tryEmptyContainer(bucket2, dest2, 1000, null, false);
        check("empty simulation reports feasible receipt", emptySim.isSuccess());
        check("empty simulation leaves destination unchanged", dest2.getFluidAmount() == 0);
        check("empty simulation leaves source unchanged", bucketTank2.getFluidAmount() == 300);

        // tryFillContainer: drain the source tank into an empty held container.
        FluidTank source = new FluidTank(1000);
        source.fill(new FluidStack(Fluids.WATER, 600), IFluidHandler.FluidAction.EXECUTE);
        ItemStack emptyBucket = new ItemStack(Items.BUCKET);
        AttachCapabilitiesEvent<ItemStack> fillEvent =
                new AttachCapabilitiesEvent<>(ItemStack.class, emptyBucket);
        TestItemFluidHandler emptyHandler = new TestItemFluidHandler(emptyBucket, new FluidTank(1000));
        fillEvent.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "empty-bucket"),
                new SimpleItemProvider(emptyHandler));

        FluidActionResult filled = FluidUtil.tryFillContainer(emptyBucket, source, 1000, null, true);
        check("fill container succeeds", filled.isSuccess());
        check("fill container empties source", source.getFluidAmount() == 0);
        check("fill container holds source fluid",
                FluidUtil.getFluidContained(emptyBucket).map(FluidStack::getAmount).orElse(0) == 600);

        // Fill simulation: source and container both unchanged.
        FluidTank source2 = new FluidTank(1000);
        source2.fill(new FluidStack(Fluids.WATER, 300), IFluidHandler.FluidAction.EXECUTE);
        ItemStack bucket4 = new ItemStack(Items.BUCKET);
        AttachCapabilitiesEvent<ItemStack> fillSimEvent =
                new AttachCapabilitiesEvent<>(ItemStack.class, bucket4);
        TestItemFluidHandler bucketHandler4 = new TestItemFluidHandler(bucket4, new FluidTank(1000));
        fillSimEvent.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "bucket4"),
                new SimpleItemProvider(bucketHandler4));

        FluidActionResult fillSim = FluidUtil.tryFillContainer(bucket4, source2, 1000, null, false);
        check("fill simulation reports feasible receipt", fillSim.isSuccess());
        check("fill simulation leaves source unchanged", source2.getFluidAmount() == 300);
        check("fill simulation leaves container empty",
                FluidUtil.getFluidContained(bucket4).isEmpty());

        // Empty-and-stow: drained container lands in the supplied inventory.
        ItemStackHandler inventory = new ItemStackHandler(2);
        FluidTank stowBucketTank = new FluidTank(1000);
        stowBucketTank.fill(new FluidStack(Fluids.LAVA, 1000), IFluidHandler.FluidAction.EXECUTE);
        ItemStack lavaBucket = new ItemStack(Items.BUCKET);
        AttachCapabilitiesEvent<ItemStack> stowEvent =
                new AttachCapabilitiesEvent<>(ItemStack.class, lavaBucket);
        TestItemFluidHandler lavaHandler = new TestItemFluidHandler(lavaBucket, stowBucketTank);
        stowEvent.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "lava-bucket"),
                new SimpleItemProvider(lavaHandler));
        FluidTank stowDest = new FluidTank(1000);

        FluidActionResult stowed = FluidUtil.tryEmptyContainerAndStow(lavaBucket, stowDest, inventory,
                1000, null, true);
        check("empty-and-stow succeeds", stowed.isSuccess());
        check("stow destination holds lava", stowDest.getFluidAmount() == 1000);
        check("stow inventory holds empty bucket",
                !inventory.getStackInSlot(0).isEmpty() && inventory.getStackInSlot(0).getItem() == Items.BUCKET);

        // Bucket item resolution.
        check("water fills to WATER_BUCKET",
                FluidUtil.getFilledBucket(new FluidStack(Fluids.WATER, 1000)).getItem() == Items.WATER_BUCKET);
        check("lava fills to LAVA_BUCKET",
                FluidUtil.getFilledBucket(new FluidStack(Fluids.LAVA, 1000)).getItem() == Items.LAVA_BUCKET);
        check("empty fluid bucket is empty", FluidUtil.getFilledBucket(FluidStack.EMPTY).isEmpty());
        FluidStack tagged = new FluidStack(Fluids.WATER, 1000, new CompoundTag());
        tagged.getOrCreateTag().putString("probe", "x");
        check("tagged fluid falls back to generic bucket",
                FluidUtil.getFilledBucket(tagged).getItem() == Items.BUCKET);
    }

    // ===================== H. Energy storage =====================

    private static void verifyEnergyStorage() {
        EnergyStorage storage = new EnergyStorage(1000, 100, 50);
        check("fresh storage empty", storage.getEnergyStored() == 0);
        check("storage capacity", storage.getMaxEnergyStored() == 1000);
        check("storage can receive", storage.canReceive());
        check("storage can extract", storage.canExtract());

        int received = storage.receiveEnergy(300, false);
        check("receive capped by maxReceive", received == 100);
        check("stored after receive", storage.getEnergyStored() == 100);

        int simulatedReceive = storage.receiveEnergy(50, true);
        check("simulated receive reports 50", simulatedReceive == 50);
        check("simulated receive does not mutate", storage.getEnergyStored() == 100);

        int extracted = storage.extractEnergy(40, false);
        check("extract reports 40", extracted == 40);
        check("stored after extract", storage.getEnergyStored() == 60);

        int simulatedExtract = storage.extractEnergy(30, true);
        check("simulated extract reports 30", simulatedExtract == 30);
        check("simulated extract does not mutate", storage.getEnergyStored() == 60);

        EnergyStorage passive = new EnergyStorage(1000, 0, 0);
        check("passive cannot receive", !passive.canReceive());
        check("passive cannot extract", !passive.canExtract());
        check("passive receive zero", passive.receiveEnergy(100, false) == 0);
        check("passive extract zero", passive.extractEnergy(100, false) == 0);

        check("empty storage singleton empty", EmptyEnergyStorage.INSTANCE.getEnergyStored() == 0);
        check("empty storage cannot receive", !EmptyEnergyStorage.INSTANCE.canReceive());
        check("empty storage cannot extract", !EmptyEnergyStorage.INSTANCE.canExtract());

        // NBT round-trip: stored energy survives serialize/deserialize.
        EnergyStorage source = new EnergyStorage(500, 200, 100);
        source.receiveEnergy(175, false);
        net.minecraft.nbt.Tag serialized = source.serializeNBT(RegistryAccess.EMPTY);
        EnergyStorage restored = new EnergyStorage(500, 200, 100);
        restored.deserializeNBT(RegistryAccess.EMPTY, serialized);
        check("energy NBT round-trip stored", restored.getEnergyStored() == 175);
        check("energy NBT round-trip capacity", restored.getMaxEnergyStored() == 500);

        // Capability token resolves through the attached-provider bridge.
        Object owner = new Object();
        AttachCapabilitiesEvent<Object> energyEvent =
                new AttachCapabilitiesEvent<>(Object.class, owner);
        EnergyStorage bridged = new EnergyStorage(1000, 100, 50);
        energyEvent.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "energy"),
                new EnergyProvider(bridged));
        LazyOptional<IEnergyStorage> energyOpt =
                CapabilityAttachBridge.resolve(owner, ForgeCapabilities.ENERGY, null);
        check("ENERGY token resolves present", energyOpt.isPresent());
        check("resolved energy receives up to allowance",
                energyOpt.resolve().receiveEnergy(120, false) == 100);
    }

    // ===================== G. Capability wiring =====================

    private record SimpleItemProvider(IFluidHandlerItem handler) implements ICapabilityProvider {
        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
            if (capability == ForgeCapabilities.FLUID_HANDLER_ITEM) {
                return LazyOptional.of(handler).cast();
            }
            return LazyOptional.empty();
        }
    }

    private record EnergyProvider(IEnergyStorage storage) implements ICapabilityProvider {
        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
            if (capability == ForgeCapabilities.ENERGY) {
                return LazyOptional.of(storage).cast();
            }
            return LazyOptional.empty();
        }
    }

    private static final class TestItemFluidHandler implements IFluidHandlerItem {
        private final ItemStack container;
        private final FluidTank tank;

        TestItemFluidHandler(ItemStack container, FluidTank tank) {
            this.container = container;
            this.tank = tank;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return tank.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return this.tank.getFluidInTank(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return this.tank.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return this.tank.isFluidValid(tank, stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return tank.fill(resource, action);
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return tank.drain(resource, action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return tank.drain(maxDrain, action);
        }
    }

    private static final class TestProvider implements ICapabilityProvider {
        private final ItemStackHandler itemHandler = new ItemStackHandler(2);
        private final FluidTank fluidHandler = new FluidTank(1000);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
            if (capability == ForgeCapabilities.ITEM_HANDLER) {
                return LazyOptional.of(itemHandler).cast();
            }
            if (capability == ForgeCapabilities.FLUID_HANDLER) {
                return LazyOptional.of(fluidHandler).cast();
            }
            return LazyOptional.empty();
        }
    }

    private static void verifyCapabilityWiring() {
        Object owner = new Object();
        AttachCapabilitiesEvent<Object> event =
                new AttachCapabilitiesEvent<>(Object.class, owner);
        event.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "handlers"), new TestProvider());

        LazyOptional<IItemHandler> itemOpt =
                CapabilityAttachBridge.resolve(owner, ForgeCapabilities.ITEM_HANDLER, null);
        check("ITEM_HANDLER resolves present", itemOpt.isPresent());
        IItemHandler itemHandler = itemOpt.resolve();
        itemHandler.insertItem(0, new ItemStack(Items.DIRT, 48), false);
        check("resolved item handler stores inserted stack",
                itemHandler.getStackInSlot(0).getCount() == 48);

        LazyOptional<IFluidHandler> fluidOpt =
                CapabilityAttachBridge.resolve(owner, ForgeCapabilities.FLUID_HANDLER, null);
        check("FLUID_HANDLER resolves present", fluidOpt.isPresent());
        IFluidHandler fluidHandler = fluidOpt.resolve();
        fluidHandler.fill(new FluidStack(Fluids.WATER, 300), IFluidHandler.FluidAction.EXECUTE);
        check("resolved fluid handler stores filled fluid", fluidHandler.getFluidInTank(0).getAmount() == 300);

        LazyOptional<?> unmatched =
                CapabilityAttachBridge.resolve(owner, ForgeCapabilities.FLUID_HANDLER_ITEM, null);
        check("unmatched token stays empty", !unmatched.isPresent());
    }

    // ===================== H. InvWrapper / PlayerMainInvWrapper / giveItemToPlayer (round13) =====================

    private static void verifyInventoryWrappers() {
        try {
            verifyInventoryWrappersUnsafe();
        } catch (Throwable failure) {
            check("inventory wrapper section ran without harness failure: " + failure, false);
        }
    }

    private static void verifyInventoryWrappersUnsafe() throws Exception {
        Inventory inv = new Inventory(null);
        InvWrapper wrapper = new InvWrapper(inv);
        check("InvWrapper reports the container size (41 for a player inventory)", wrapper.getSlots() == 41);
        check("InvWrapper slot starts empty", wrapper.getStackInSlot(0).isEmpty());

        ItemStack simulatedRemainder = wrapper.insertItem(0, new ItemStack(Items.DIRT, 10), true);
        check("InvWrapper simulate insert returns empty remainder", simulatedRemainder.isEmpty());
        check("InvWrapper simulate insert leaves the slot untouched", inv.getItem(0).isEmpty());

        ItemStack remainder = wrapper.insertItem(0, new ItemStack(Items.DIRT, 10), false);
        check("InvWrapper insert commits the stack", remainder.isEmpty() && inv.getItem(0).getCount() == 10);
        ItemStack topped = wrapper.insertItem(0, new ItemStack(Items.DIRT, 5), false);
        check("InvWrapper insert tops up the existing matching stack",
                topped.isEmpty() && inv.getItem(0).getCount() == 15);

        ItemStack stone = wrapper.insertItem(1, new ItemStack(Items.STONE, 1), false);
        check("InvWrapper accepts a different item in another slot", stone.isEmpty());
        ItemStack mismatch = wrapper.insertItem(1, new ItemStack(Items.DIRT, 3), false);
        check("InvWrapper rejects a non-stackable item in an occupied slot",
                mismatch.getCount() == 3 && inv.getItem(1).getCount() == 1);

        ItemStack overflow = wrapper.insertItem(2, new ItemStack(Items.DIRT, 70), false);
        check("InvWrapper caps at the slot limit and returns the overflow",
                overflow.getCount() == 6 && inv.getItem(2).getCount() == 64);

        ItemStack extractSim = wrapper.extractItem(0, 20, true);
        check("InvWrapper extract simulate reports what would be taken",
                extractSim.getCount() == 15 && inv.getItem(0).getCount() == 15);
        ItemStack extracted = wrapper.extractItem(0, 20, false);
        check("InvWrapper extract commits and empties the slot",
                extracted.getCount() == 15 && inv.getItem(0).isEmpty());
        check("InvWrapper extract of 0 returns empty", wrapper.extractItem(1, 0, false).isEmpty());

        wrapper.setStackInSlot(3, new ItemStack(Items.APPLE, 4));
        check("InvWrapper setStackInSlot writes through",
                inv.getItem(3).is(Items.APPLE) && inv.getItem(3).getCount() == 4);
        boolean threw = false;
        try {
            wrapper.getStackInSlot(41);
        } catch (RuntimeException expected) {
            threw = true;
        }
        check("InvWrapper rejects an out-of-range slot", threw);

        // PlayerMainInvWrapper: 36 main slots only (armor/off-hand compartments excluded).
        InvWrapper main = newPlayerMainWrapper(inv);
        check("PlayerMainInvWrapper exposes 36 main slots", main.getSlots() == 36);
        check("PlayerMainInvWrapper wraps the same inventory", main.getInv() == inv);
        ItemStack mainOverflow = main.insertItem(35, new ItemStack(Items.DIRT, 70), false);
        check("PlayerMainInvWrapper accepts at the last main slot with a 64 cap",
                mainOverflow.getCount() == 6 && inv.getItem(35).getCount() == 64);

        // giveItemToPlayer: fallback to the player's main inventory, topped-up-first stacking.
        Inventory pInv = new Inventory(null);
        Player player = fakePlayer(pInv);
        check("fake player exposes the allocated inventory", player.getInventory() == pInv);
        ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(Items.DIRT, 100));
        check("giveItemToPlayer fills the first stack to 64 then spills into the next slot",
                pInv.getItem(0).getCount() == 64 && pInv.getItem(1).getCount() == 36);
        ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(Items.DIRT, 10));
        check("giveItemToPlayer tops up a compatible stack before empty slots",
                pInv.getItem(1).getCount() == 46 && pInv.getItem(2).isEmpty());

        // Attached ITEM_HANDLER provider takes precedence over the inventory fallback.
        Inventory p2Inv = new Inventory(null);
        Player p2 = fakePlayer(p2Inv);
        TestItemProvider provider = new TestItemProvider(new ItemStackHandler(2));
        AttachCapabilitiesEvent<Object> attach = new AttachCapabilitiesEvent<>(Object.class, p2);
        attach.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "player_handler"), provider);
        ItemHandlerHelper.giveItemToPlayer(p2, new ItemStack(Items.DIRT, 100), 0);
        check("giveItemToPlayer routes into an attached ITEM_HANDLER capability",
                provider.handler.getStackInSlot(0).getCount() == 64
                        && provider.handler.getStackInSlot(1).getCount() == 36);
        check("attached handler takes precedence over the inventory fallback", p2Inv.getItem(0).isEmpty());

        ItemHandlerHelper.giveItemToPlayer(null, new ItemStack(Items.DIRT, 1));
        ItemHandlerHelper.giveItemToPlayer(player, ItemStack.EMPTY);
        check("giveItemToPlayer tolerates null player / empty stack", true);
    }

    private static PlayerMainInvWrapper newPlayerMainWrapper(Inventory inventory) throws Exception {
        java.lang.reflect.Constructor<PlayerMainInvWrapper> ctor =
                PlayerMainInvWrapper.class.getDeclaredConstructor(Inventory.class);
        ctor.setAccessible(true);
        return ctor.newInstance(inventory);
    }

    /**
     * Allocate a ServerPlayer without running constructors and inject the given inventory. The
     * {@code Inventory.player} back-reference is wired reflectively; stale attachments left by an
     * earlier test are cleared because {@code Entity} equality is keyed on the (zero) entity id
     * assigned by the unsafe allocation, so the family service sees a single shared owner.
     */
    private static Player fakePlayer(Inventory inventory) throws Exception {
        Player player = (Player) unsafeAllocate(net.minecraft.server.level.ServerPlayer.class);
        setField(player, Player.class, "inventory", inventory);
        setField(inventory, Inventory.class, "player", player);
        AttachmentService.global().clear(player);
        return player;
    }

    private static Object unsafeAllocate(Class<?> type) throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        java.lang.reflect.Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        java.lang.reflect.Method allocateInstance = unsafeClass.getMethod("allocateInstance", Class.class);
        return allocateInstance.invoke(unsafe, type);
    }

    private static void setField(Object target, Class<?> declaring, String name, Object value) throws Exception {
        java.lang.reflect.Field field = declaring.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    // ===================== Round14-B: InvWrapper NBT round-trip =====================

    private static void verifyInvWrapperNbt() throws Exception {
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        Inventory source = new Inventory(null);
        InvWrapper wrapper = new InvWrapper(source);
        wrapper.insertItem(0, new ItemStack(Items.DIRT, 10), false);
        wrapper.insertItem(1, new ItemStack(Items.STONE, 16), false);

        CompoundTag nbt = wrapper.serializeNBT(registries);
        check("InvWrapper NBT records item list", nbt.contains("Items"));

        Inventory target = new Inventory(null);
        InvWrapper restored = new InvWrapper(target);
        restored.deserializeNBT(registries, nbt);
        check("InvWrapper NBT restores slot 0 item", restored.getStackInSlot(0).is(Items.DIRT));
        check("InvWrapper NBT restores slot 0 count", restored.getStackInSlot(0).getCount() == 10);
        check("InvWrapper NBT restores slot 1 item", restored.getStackInSlot(1).is(Items.STONE));
        check("InvWrapper NBT restores slot 1 count", restored.getStackInSlot(1).getCount() == 16);
        check("InvWrapper NBT leaves empty slot 2 empty", restored.getStackInSlot(2).isEmpty());

        // Stale stacks in slots absent from the tag come back empty.
        Inventory stale = new Inventory(null);
        InvWrapper staleWrapper = new InvWrapper(stale);
        staleWrapper.setStackInSlot(3, new ItemStack(Items.APPLE, 5));
        staleWrapper.deserializeNBT(registries, nbt);
        check("InvWrapper NBT clears stale slot 3", staleWrapper.getStackInSlot(3).isEmpty());
    }

    // ===================== Round14-B: PlayerMainInvWrapper menu broadcast =====================

    static final class RecordingMenu extends AbstractContainerMenu {
        int broadcasts;

        RecordingMenu() {
            super(null, 0);
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void broadcastChanges() {
            broadcasts++;
        }
    }

    private static void verifyPlayerMainInvBroadcast() throws Exception {
        Inventory inv = new Inventory(null);
        Player player = fakePlayer(inv);
        RecordingMenu menu = new RecordingMenu();
        setField(player, Player.class, "containerMenu", menu);

        PlayerMainInvWrapper main = newPlayerMainWrapper(inv);
        main.insertItem(0, new ItemStack(Items.DIRT, 10), false);
        check("server insert broadcasts the container menu", menu.broadcasts == 1);

        main.insertItem(0, new ItemStack(Items.DIRT, 5), true);
        check("simulate insert does not broadcast", menu.broadcasts == 1);
    }

    // ===================== Round14-B: player fallback ITEM_HANDLER auto-attach =====================

    private static void verifyPlayerAutoAttach() throws Exception {
        Inventory inv = new Inventory(null);
        Player player = fakePlayer(inv);
        CapabilityAttachBridge.onEntity(player);

        LazyOptional<IItemHandler> resolved =
                CapabilityAttachBridge.resolve(player, ForgeCapabilities.ITEM_HANDLER, null);
        check("auto-attached player exposes ITEM_HANDLER", resolved.isPresent());
        IItemHandler handler = resolved.resolve();
        ItemStack remainderAuto = handler.insertItem(0, new ItemStack(Items.DIRT, 20), false);
        check("resolved handler accepts the whole stack", remainderAuto.isEmpty());
        check("resolved player handler writes into the main inventory", inv.getItem(0).getCount() == 20);
        check("fallback handler is the main-inventory wrapper",
                handler instanceof PlayerMainInvWrapper);
    }

    // ===================== Round14-B: giveItemToPlayer overflow drop =====================

    static final class RecordingPlayer extends ServerPlayer {
        List<ItemStack> dropped;

        RecordingPlayer() {
            super(null, null, new GameProfile(UUID.randomUUID(), "probe"), null);
        }

        @Override
        public ItemEntity drop(ItemStack stack, boolean addToExisting) {
            dropped.add(stack);
            return null;
        }
    }

    private static RecordingPlayer allocateRecordingPlayer() throws Exception {
        RecordingPlayer player = (RecordingPlayer) unsafeAllocate(RecordingPlayer.class);
        Inventory inventory = new Inventory(null);
        setField(player, Player.class, "inventory", inventory);
        setField(inventory, Inventory.class, "player", player);
        setField(player, RecordingPlayer.class, "dropped", new ArrayList<ItemStack>());
        // Unsafe-allocated entities share the family attachment owner by zero entity id; clear the
        // leftover provider from an earlier test so the give path reaches the inventory fallback.
        AttachmentService.global().clear(player);
        return player;
    }

    private static void verifyOverflowDrop() throws Exception {
        RecordingPlayer player = allocateRecordingPlayer();
        Inventory inv = player.getInventory();
        for (int slot = 0; slot < 36; slot++) {
            inv.setItem(slot, new ItemStack(Items.DIRT, 64));
        }
        ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(Items.DIRT, 30));
        check("overflow drops one remainder stack", player.dropped.size() == 1);
        check("overflow remainder carries the refused count", player.dropped.get(0).getCount() == 30);
        check("overflow remainder matches the given item", player.dropped.get(0).is(Items.DIRT));

        RecordingPlayer fresh = allocateRecordingPlayer();
        ItemHandlerHelper.giveItemToPlayer(fresh, new ItemStack(Items.DIRT, 10));
        check("fitting give does not drop", fresh.dropped.isEmpty());
        check("fitting give fills the first inventory slot", fresh.getInventory().getItem(0).getCount() == 10);
    }

    // ===================== Round14-B: fluid pickup / placement guards =====================

    private static void verifyFluidPlacePickupGuards() throws Exception {
        BlockPos pos = new BlockPos(4, 64, 8);
        Inventory inv = new Inventory(null);
        Player player = fakePlayer(inv);
        FluidTank tank = new FluidTank(1000);
        IFluidHandler nullHandler = null;

        check("pickup with empty container fails",
                !FluidUtil.tryPickUpFluid(new ItemStack(Items.BUCKET), player, null, pos, Direction.UP).isSuccess());
        check("pickup with null player fails",
                !FluidUtil.tryPickUpFluid(new ItemStack(Items.BUCKET), null, null, pos, Direction.UP).isSuccess());

        check("place with null level fails",
                !FluidUtil.tryPlaceFluid(player, null, InteractionHand.MAIN_HAND, pos, tank,
                        new FluidStack(Fluids.WATER, 1000)));
        check("place with null hand fails",
                !FluidUtil.tryPlaceFluid(player, null, null, pos, tank, new FluidStack(Fluids.WATER, 1000)));
        check("place with empty fluid fails",
                !FluidUtil.tryPlaceFluid(player, null, InteractionHand.MAIN_HAND, pos, tank, FluidStack.EMPTY));
        check("place with null handler fails",
                !FluidUtil.tryPlaceFluid(player, null, InteractionHand.MAIN_HAND, pos, nullHandler,
                        new FluidStack(Fluids.WATER, 1000)));
    }

    // ===================== I. world-level capability lookup (round13) =====================

    private static void verifyWorldFluidLookup() {
        BlockPos pos = new BlockPos(3, 64, -2);
        check("resolveAt with null level is empty",
                !CapabilityAttachBridge.resolveAt(null, pos, ForgeCapabilities.FLUID_HANDLER, null).isPresent());
        check("resolveAt with null pos is empty",
                !CapabilityAttachBridge.resolveAt(new FakeLevel(), null, ForgeCapabilities.FLUID_HANDLER, null).isPresent());
        check("resolveAt with null capability is empty",
                !CapabilityAttachBridge.resolveAt(new FakeLevel(), pos, null, null).isPresent());

        FakeLevel level = new FakeLevel();
        Object blockEntity = new Object();
        AttachCapabilitiesEvent<Object> attach = new AttachCapabilitiesEvent<>(Object.class, blockEntity);
        attach.addCapability(ResourceLocation.fromNamespaceAndPath("selftest", "world_handler"), new TestProvider());
        level.put(pos, blockEntity);
        check("FakeLevel exposes the block entity at pos", level.getBlockEntity(pos) == blockEntity);

        LazyOptional<IFluidHandler> found =
                CapabilityAttachBridge.resolveAt(level, pos, ForgeCapabilities.FLUID_HANDLER, Direction.UP);
        check("resolveAt resolves the block entity's FLUID_HANDLER", found.isPresent());
        IFluidHandler resolved = found.resolve();
        resolved.fill(new FluidStack(Fluids.WATER, 250), IFluidHandler.FluidAction.EXECUTE);
        check("resolved world handler keeps the filled fluid", resolved.getFluidInTank(0).getAmount() == 250);
        check("resolveAt returns empty for an empty position",
                !CapabilityAttachBridge.resolveAt(level, new BlockPos(9, 9, 9),
                        ForgeCapabilities.FLUID_HANDLER, null).isPresent());
        check("resolveAt returns empty when no provider supplies the token",
                !CapabilityAttachBridge.resolveAt(level, pos, ForgeCapabilities.ENERGY, null).isPresent());
        check("resolveAt returns empty for a level without getBlockEntity(BlockPos)",
                !CapabilityAttachBridge.resolveAt("not-a-level", pos, ForgeCapabilities.FLUID_HANDLER, null).isPresent());
        check("resolveAt isolates a throwing lookup",
                !CapabilityAttachBridge.resolveAt(new ThrowingLevel(), pos,
                        ForgeCapabilities.FLUID_HANDLER, null).isPresent());
        check("FluidUtil.getFluidHandler(null level, ...) is empty",
                !FluidUtil.getFluidHandler(null, pos, null).isPresent());
    }

    public static final class FakeLevel {
        private final java.util.Map<BlockPos, Object> blockEntities = new java.util.HashMap<>();

        public Object getBlockEntity(BlockPos pos) {
            return blockEntities.get(pos);
        }

        void put(BlockPos pos, Object blockEntity) {
            blockEntities.put(pos, blockEntity);
        }
    }

    public static final class ThrowingLevel {
        public Object getBlockEntity(BlockPos pos) {
            throw new IllegalStateException("boom");
        }
    }

    private static final class TestItemProvider implements ICapabilityProvider {
        final ItemStackHandler handler;

        TestItemProvider(ItemStackHandler handler) {
            this.handler = handler;
        }

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
            if (capability == ForgeCapabilities.ITEM_HANDLER) {
                return LazyOptional.of(handler).cast();
            }
            return LazyOptional.empty();
        }
    }
}
