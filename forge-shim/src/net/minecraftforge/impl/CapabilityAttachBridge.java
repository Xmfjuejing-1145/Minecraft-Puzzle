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

import dev.puzzle.platform.forge.family.attachment.AttachmentService;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.EventBus;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Object-creation bridge for the Forge capability lane (ADR-0003 阶段 E / round7 阶段 E 创建钩子).
 *
 * <p>Static entry points are called from injected vanilla bytecode at the tail of the {@link Entity},
 * {@link BlockEntity}, {@link ItemStack} and {@link Level} constructors (see
 * {@code dev.puzzle.compat.AttachCreationHookCompat}). Each entry point builds a typed
 * {@link AttachCapabilitiesEvent} and posts it to the shared game bus; mod listeners attach their
 * providers through {@code addCapability}, which mirrors onto the family {@link AttachmentService}
 * under {@code owner = the freshly created object}.</p>
 *
 * <p>Performance / recursion guards:</p>
 * <ul>
 *   <li>cheap early-out: when no listener is registered for {@link AttachCapabilitiesEvent}, the
 *       bridge returns before building the event; this keeps the extremely frequent {@link ItemStack}
 *       construction path light while no capability mod is loaded;</li>
 *   <li>every post is wrapped so a listener failure cannot break the vanilla construction path;</li>
 *   <li>the bridge only stores the object reference and dispatches the event; it never constructs
 *       another vanilla object, so constructor re-entrancy is avoided.</li>
 * </ul>
 *
 * <p>The object-level {@link #resolve(Object, Capability, Direction)} helper reads the providers
 * attached to an owner (both auto-attached through the creation hook and explicitly attached
 * through the event) and resolves the requested token, first present optional winning. Optional
 * instances handed out through {@code resolve} are tracked per owner; {@link #detach(Object)}
 * invalidates every tracked optional so callers still holding one see it go empty (mirroring the
 * real Forge {@code CapabilityDispatcher.invalidate()} traversal).</p>
 *
 * <p>NBT persistence: {@link #writeAttachments(Object, Tag, HolderLookup.Provider)} exports the
 * owner's attachment snapshot through the family {@link AttachmentSerializer} contract and writes
 * it into a {@link CompoundTag} subtag; {@link #readAttachments(Object, Tag, HolderLookup.Provider)}
 * restores the snapshot onto a (new) owner. The neutral → NBT codec covers String / Number /
 * Boolean / byte[] / Map / List, Java arrays, enums, {@link ResourceLocation} and {@link ItemStack};
 * any other shape is passed through as a string and is not reliably persisted.</p>
 */
public final class CapabilityAttachBridge {

    /** CompoundTag subtag holding the owner's attachment snapshot on save / load. */
    public static final String ATTACHMENTS_KEY = "puzzle:attachments";

    /** Attachment key for the player's fallback {@code ITEM_HANDLER} provider. */
    private static final String PLAYER_ITEM_HANDLER_KEY = "forge:item_handler";

    /** Per-owner detach listeners registered through {@link AttachCapabilitiesEvent#addListener}. */
    private static final Map<Object, List<Runnable>> DETACH_LISTENERS = new ConcurrentHashMap<>();

    /** Per-owner handed-out {@link LazyOptional} instances, traced for invalidate on detach. */
    private static final Map<Object, List<LazyOptional<?>>> HANDED_OUT = new ConcurrentHashMap<>();

    private CapabilityAttachBridge() {
    }

    /** Whether the game bus has any {@link AttachCapabilitiesEvent} listener. */
    private static boolean hasAttachListeners() {
        try {
            if (MinecraftForge.EVENT_BUS instanceof EventBus bus) {
                return bus.listenerCount(AttachCapabilitiesEvent.class) > 0;
            }
        } catch (Throwable ignored) {
            // Fall through to the conservative post-anyway path.
        }
        return true;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void fire(Object obj) {
        if (obj == null || !hasAttachListeners()) {
            return;
        }
        try {
            AttachCapabilitiesEvent event = new AttachCapabilitiesEvent(obj.getClass(), obj);
            MinecraftForge.EVENT_BUS.post(event);
            List<Runnable> listeners = event.getListeners();
            if (!listeners.isEmpty()) {
                DETACH_LISTENERS.put(obj, new ArrayList<>(listeners));
            }
        } catch (Throwable failure) {
            System.out.println("[Puzzle] forge AttachCapabilitiesEvent bridge failed: " + failure);
        }
    }

    /** Called at the tail of the Entity constructor. */
    public static void onEntity(Object entity) {
        fire(entity);
        if (entity instanceof Player player) {
            attachPlayerItemHandler(player);
        }
    }

    /**
     * Attach the player's fallback {@code ITEM_HANDLER} provider after the attach event has fired,
     * so a provider a mod attached through the event remains first in resolution order and wins.
     */
    private static void attachPlayerItemHandler(Player player) {
        if (AttachmentService.global().has(player, PLAYER_ITEM_HANDLER_KEY)) {
            return;
        }
        AttachmentService.global().attach(player, PLAYER_ITEM_HANDLER_KEY, new PlayerItemHandlerProvider(player));
    }

    /** Called at the tail of the BlockEntity constructor. */
    public static void onBlockEntity(Object blockEntity) {
        fire(blockEntity);
    }

    /** Called at the tail of the deepest ItemStack constructor. */
    public static void onItemStack(Object stack) {
        fire(stack);
    }

    /** Called at the tail of the Level constructor. */
    public static void onLevel(Object level) {
        fire(level);
    }

    /**
     * Resolve {@code capability} from every provider attached to {@code owner} (auto-attached
     * through the creation hook and explicitly attached through the event). The first present
     * optional wins; empty when no attached provider supplies the token. The present optional is
     * registered in the per-owner handed-out trace so a later {@link #detach(Object)} invalidates
     * it too.
     *
     * @param owner      the object the providers are attached to
     * @param capability token to resolve
     * @param side       capability side (block/fluid context); may be {@code null}
     */
    public static <T> LazyOptional<T> resolve(Object owner, Capability<T> capability, Direction side) {
        if (owner == null || capability == null) {
            return LazyOptional.empty();
        }
        for (AttachmentService.Entry entry : AttachmentService.global().entries(owner)) {
            if (entry.value() instanceof ICapabilityProvider provider) {
                LazyOptional<T> resolved = CapabilityManager.resolve(provider, capability, side);
                if (resolved != null && resolved.isPresent()) {
                    recordHandedOut(owner, resolved);
                    return resolved;
                }
            }
        }
        return LazyOptional.empty();
    }

    /** Cached {@code getBlockEntity(BlockPos)} lookup per level class (world-level query path). */
    private static final Map<Class<?>, java.lang.reflect.Method> BLOCK_ENTITY_LOOKUPS = new ConcurrentHashMap<>();

    /** Marker for a level class that does not expose a public {@code getBlockEntity(BlockPos)}. */
    private static final java.lang.reflect.Method NO_LOOKUP;

    static {
        try {
            NO_LOOKUP = Object.class.getMethod("toString");
        } catch (NoSuchMethodException impossible) {
            throw new ExceptionInInitializerError(impossible);
        }
    }

    /**
     * World-level capability query: resolve the block entity at {@code pos} on {@code level} and
     * hand the query to {@link #resolve(Object, Capability, Direction)} on that block entity. This
     * is the semantics behind Forge's 3-argument {@code Level#getCapability(Capability, BlockPos,
     * Direction)} (installed onto {@code Level} by
     * {@code dev.puzzle.compat.CapabilityMethodCompat}) and therefore behind
     * {@code FluidUtil.getFluidHandler(Level, BlockPos, Direction)}.
     *
     * <p>The block-entity lookup is reflective ({@code level.getBlockEntity(BlockPos)}) so the
     * bridge stays usable with any level-shaped object and does not force a {@code Level} subclass;
     * a missing or throwing lookup degrades to {@link LazyOptional#empty()}. {@code null} level,
     * position or capability also resolve empty.</p>
     */
    public static <T> LazyOptional<T> resolveAt(Object level, Object pos, Capability<T> capability,
            Direction side) {
        if (level == null || pos == null || capability == null) {
            return LazyOptional.empty();
        }
        Object blockEntity = blockEntityAt(level, pos);
        if (blockEntity == null) {
            return LazyOptional.empty();
        }
        return resolve(blockEntity, capability, side);
    }

    /** Reflectively invoke {@code level.getBlockEntity(pos)}; {@code null} when unavailable. */
    private static Object blockEntityAt(Object level, Object pos) {
        try {
            java.lang.reflect.Method lookup = BLOCK_ENTITY_LOOKUPS.computeIfAbsent(level.getClass(),
                    CapabilityAttachBridge::findBlockEntityLookup);
            if (lookup == NO_LOOKUP) {
                return null;
            }
            return lookup.invoke(level, pos);
        } catch (Throwable failure) {
            System.out.println("[Puzzle] forge capability block-entity lookup failed: " + failure);
            return null;
        }
    }

    private static java.lang.reflect.Method findBlockEntityLookup(Class<?> levelClass) {
        try {
            return levelClass.getMethod("getBlockEntity", net.minecraft.core.BlockPos.class);
        } catch (Throwable missing) {
            return NO_LOOKUP;
        }
    }

    /**
     * Detach every attachment on {@code owner}: run the event-registered detach listeners (each
     * isolated so one failure cannot break the rest), invalidate every optional handed out for the
     * owner (listeners on those optionals are notified), then clear the owner's entries from the
     * family {@link AttachmentService}, firing each entry's remove callback. After detach,
     * {@link #resolve(Object, Capability, Direction)} returns empty for the owner.
     */
    public static void detach(Object owner) {
        if (owner == null) {
            return;
        }
        List<Runnable> listeners = DETACH_LISTENERS.remove(owner);
        if (listeners != null) {
            for (Runnable listener : listeners) {
                try {
                    listener.run();
                } catch (Throwable failure) {
                    System.out.println("[Puzzle] forge capability detach listener failed: " + failure);
                }
            }
        }
        invalidateHandedOut(owner);
        AttachmentService.global().clear(owner);
    }

    /** Whether detach listeners are currently registered for {@code owner} (diagnostics/self-test). */
    public static boolean hasDetachListeners(Object owner) {
        return owner != null && DETACH_LISTENERS.containsKey(owner);
    }

    /** Number of optional instances handed out for {@code owner} (diagnostics/self-test). */
    public static int handedOutCount(Object owner) {
        if (owner == null) {
            return 0;
        }
        List<LazyOptional<?>> handed = HANDED_OUT.get(owner);
        return handed == null ? 0 : handed.size();
    }

    /**
     * Detach the block entity currently at {@code pos} on {@code level}. The vanilla
     * {@code Level#removeBlockEntity(BlockPos)} entry point calls this after the block entity has
     * been removed from the chunk. Lookup is reflective so the bridge does not hold a
     * {@code BlockPos} / {@code Level} compile-time reference.
     */
    public static void detachBlockEntityAt(Object level, Object pos) {
        if (level == null || pos == null) {
            return;
        }
        try {
            java.lang.reflect.Method lookup = level.getClass().getMethod("getBlockEntity", pos.getClass());
            Object blockEntity = lookup.invoke(level, pos);
            detach(blockEntity);
        } catch (Throwable failure) {
            System.out.println("[Puzzle] forge capability detach block-entity-at failed: " + failure);
        }
    }

    /**
     * Detach every block entity held by the unloading chunk. The vanilla
     * {@code ServerLevel#unload(LevelChunk)} entry point calls this; chunk-level entity eviction
     * otherwise travels through {@code Level#removeBlockEntity} / {@code Entity#setRemoved}.
     */
    public static void detachChunk(Object chunk) {
        if (chunk == null) {
            return;
        }
        try {
            java.lang.reflect.Method entities = chunk.getClass().getMethod("getBlockEntities");
            Object map = entities.invoke(chunk);
            if (map instanceof Map<?, ?> blockEntities) {
                for (Object blockEntity : blockEntities.values()) {
                    detach(blockEntity);
                }
            }
        } catch (Throwable failure) {
            System.out.println("[Puzzle] forge capability detach chunk failed: " + failure);
        }
    }

    // ------------------------------------------------------------------ NBT persistence

    /**
     * Export the owner's attachment snapshot and write it into a {@link CompoundTag} subtag of
     * {@code tag}. Non-compound tags are skipped (isolated). Serialization failures per entry are
     * already isolated by the family {@link AttachmentService#export(Object)}.
     *
     * @param owner      the object the attachments are attached to
     * @param tag        save-data tag the snapshot is written into
     * @param registries registry lookup provider (reserved for component codec lookups; nullable)
     */
    public static void writeAttachments(Object owner, Tag tag, HolderLookup.Provider registries) {
        if (!(tag instanceof CompoundTag compound) || owner == null) {
            return;
        }
        Map<String, Object> snapshot = AttachmentService.global().export(owner);
        CompoundTag attachments = new CompoundTag();
        for (Map.Entry<String, Object> entry : snapshot.entrySet()) {
            Tag serialized = neutralToTag(entry.getValue(), registries);
            if (serialized != null) {
                attachments.put(entry.getKey(), serialized);
            }
        }
        compound.put(ATTACHMENTS_KEY, attachments);
    }

    /**
     * Restore the attachment snapshot saved under {@link #ATTACHMENTS_KEY} onto {@code owner}.
     * Entries without a serializer are attached raw by the family service. Non-compound tags and
     * missing subtags are tolerated.
     *
     * @param owner      the object the snapshot is restored onto (the new load target)
     * @param tag        load-data tag the snapshot is read from
     * @param registries registry lookup provider (reserved; nullable)
     */
    public static void readAttachments(Object owner, Tag tag, HolderLookup.Provider registries) {
        if (!(tag instanceof CompoundTag compound) || owner == null) {
            return;
        }
        Tag attachments = compound.get(ATTACHMENTS_KEY);
        if (!(attachments instanceof CompoundTag saved)) {
            return;
        }
        Map<String, Object> snapshot = new LinkedHashMap<>();
        for (String key : saved.getAllKeys()) {
            Tag value = saved.get(key);
            if (value != null) {
                snapshot.put(key, tagToNeutral(value));
            }
        }
        AttachmentService.global().importExport(owner, snapshot);
    }

    /**
     * Reconstruct an {@link ItemStack} from its saved NBT tag through the static
     * {@code ItemStack.parse(Provider, Tag)} factory. The static factory cannot be hooked at the
     * {@link ItemStack} constructor, so the read side is restored here for any serializer that
     * persists a stack as its NBT compound.
     *
     * @param tag         saved stack tag (compound)
     * @param registries  registry lookup provider (nullable)
     * @return the parsed stack, or empty when the tag cannot be parsed
     */
    public static Optional<ItemStack> readItemStack(Tag tag, HolderLookup.Provider registries) {
        if (tag == null) {
            return Optional.empty();
        }
        try {
            return ItemStack.parse(registries, tag);
        } catch (Throwable failure) {
            System.out.println("[Puzzle] forge ItemStack.parse restore failed: " + failure);
            return Optional.empty();
        }
    }

    /** Serialize the handed-out optional so a later detach can invalidate it. */
    private static void recordHandedOut(Object owner, LazyOptional<?> optional) {
        HANDED_OUT.computeIfAbsent(owner, k -> Collections.synchronizedList(new ArrayList<>()))
                .add(optional);
    }

    /** Invalidate every optional handed out for the owner; listener failures are isolated. */
    private static void invalidateHandedOut(Object owner) {
        List<LazyOptional<?>> handed = HANDED_OUT.remove(owner);
        if (handed == null) {
            return;
        }
        for (LazyOptional<?> optional : handed) {
            try {
                optional.invalidate();
            } catch (Throwable failure) {
                System.out.println("[Puzzle] forge capability handed-out invalidate failed: " + failure);
            }
        }
    }

    // ------------------------------------------------------------------ neutral ↔ NBT codec

    private static Tag neutralToTag(Object value, HolderLookup.Provider registries) {
        if (value == null) {
            return null;
        }
        if (value instanceof Tag tag) {
            return tag;
        }
        if (value instanceof String string) {
            return net.minecraft.nbt.StringTag.valueOf(string);
        }
        if (value instanceof Boolean bool) {
            return net.minecraft.nbt.ByteTag.valueOf(bool ? (byte) 1 : (byte) 0);
        }
        if (value instanceof byte[] bytes) {
            return new ByteArrayTag(bytes);
        }
        if (value instanceof Number number) {
            return numberToTag(number);
        }
        if (value instanceof ResourceLocation location) {
            return net.minecraft.nbt.StringTag.valueOf(location.toString());
        }
        if (value instanceof ItemStack stack) {
            return stack.save(registries, new CompoundTag());
        }
        if (value instanceof Enum<?> constant) {
            return net.minecraft.nbt.StringTag.valueOf(constant.name());
        }
        if (value instanceof Map<?, ?> map) {
            CompoundTag compound = new CompoundTag();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                Tag child = neutralToTag(entry.getValue(), registries);
                if (child != null) {
                    compound.put(String.valueOf(entry.getKey()), child);
                }
            }
            return compound;
        }
        if (value instanceof List<?> list) {
            ListTag listTag = new ListTag();
            for (Object item : list) {
                Tag child = neutralToTag(item, registries);
                if (child != null) {
                    listTag.addTag(listTag.size(), child);
                }
            }
            return listTag;
        }
        if (value.getClass().isArray()) {
            // Java array → neutral list; element codec recurses element by element.
            int length = Array.getLength(value);
            ListTag listTag = new ListTag();
            for (int i = 0; i < length; i++) {
                Tag child = neutralToTag(Array.get(value, i), registries);
                if (child != null) {
                    listTag.addTag(listTag.size(), child);
                }
            }
            return listTag;
        }
        // Unknown neutral shape: pass through as a string (not reliably persisted; see bridge javadoc).
        return net.minecraft.nbt.StringTag.valueOf(String.valueOf(value));
    }

    private static Tag numberToTag(Number number) {
        if (number instanceof Byte b) {
            return net.minecraft.nbt.ByteTag.valueOf(b);
        }
        if (number instanceof Short s) {
            return net.minecraft.nbt.ShortTag.valueOf(s);
        }
        if (number instanceof Integer i) {
            return net.minecraft.nbt.IntTag.valueOf(i);
        }
        if (number instanceof Long l) {
            return net.minecraft.nbt.LongTag.valueOf(l);
        }
        if (number instanceof Float f) {
            return net.minecraft.nbt.FloatTag.valueOf(f);
        }
        if (number instanceof Double d) {
            return net.minecraft.nbt.DoubleTag.valueOf(d);
        }
        return net.minecraft.nbt.DoubleTag.valueOf(number.doubleValue());
    }

    private static Object tagToNeutral(Tag tag) {
        if (tag == null) {
            return null;
        }
        return switch (tag.getId()) {
            case Tag.TAG_COMPOUND -> {
                CompoundTag compound = (CompoundTag) tag;
                Map<String, Object> map = new LinkedHashMap<>();
                for (String key : compound.getAllKeys()) {
                    map.put(key, tagToNeutral(compound.get(key)));
                }
                yield map;
            }
            case Tag.TAG_LIST -> {
                ListTag list = (ListTag) tag;
                List<Object> out = new ArrayList<>();
                for (int i = 0; i < list.size(); i++) {
                    out.add(tagToNeutral(list.get(i)));
                }
                yield out;
            }
            case Tag.TAG_BYTE -> {
                byte b = ((net.minecraft.nbt.ByteTag) tag).getAsByte();
                yield b == 0 || b == 1 ? (b != 0) : b;
            }
            case Tag.TAG_SHORT -> ((net.minecraft.nbt.ShortTag) tag).getAsShort();
            case Tag.TAG_INT -> ((net.minecraft.nbt.IntTag) tag).getAsInt();
            case Tag.TAG_LONG -> ((net.minecraft.nbt.LongTag) tag).getAsLong();
            case Tag.TAG_FLOAT -> ((net.minecraft.nbt.FloatTag) tag).getAsFloat();
            case Tag.TAG_DOUBLE -> ((net.minecraft.nbt.DoubleTag) tag).getAsDouble();
            case Tag.TAG_BYTE_ARRAY -> ((ByteArrayTag) tag).getAsByteArray();
            case Tag.TAG_STRING -> ((net.minecraft.nbt.StringTag) tag).getAsString();
            default -> tag.toString();
        };
    }
}
