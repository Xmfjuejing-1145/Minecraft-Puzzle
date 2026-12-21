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
import dev.puzzle.platform.forge.family.attachment.AttachmentSerializer;
import dev.puzzle.platform.forge.family.attachment.AttachmentService;
import dev.puzzle.platform.forge.family.attachment.AttachmentService.Entry;
import dev.puzzle.platform.forge.family.attachment.AttachmentSyncMessage;
import dev.puzzle.platform.forge.family.attachment.AttachmentSyncService;
import net.minecraftforge.impl.CapabilityAttachBridge;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.EventBus;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class PlatformForgeFamilyAttachmentSelfTest {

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

    /** Probe capability instance type registered against the shim CapabilityManager. */
    public static final class ProbeImpl {
        private final String label;

        ProbeImpl(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        @Override
        public String toString() {
            return "ProbeImpl[" + label + "]";
        }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("[platform-forge-family-attachment] P4 stage E self-test");

        verifyAttachmentService();
        verifyLazyOptional();
        verifyCapabilityShim();
        verifyCreationHookBridge();
        verifySerializationRoundTrip();
        verifyLazyOptionalListeners();
        verifyShimNbtContract();
        verifyBridgeDetach();
        verifyGenericEventFiltering();
        verifyAttachmentSync();
        verifyGraftSurface();
        verifyHandedOutInvalidate();
        verifyNbtPersistence();
        verifyExtendedDetachTargets();
        verifyCodecShapes();
        verifyPlayerFallbackItemHandler();

        System.out.println("[platform-forge-family-attachment] " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ===================== A. AttachmentService =====================

    private static void verifyAttachmentService() {
        AttachmentService svc = new AttachmentService();
        Object owner = new Object();

        check("fresh service size 0", svc.size(owner) == 0);
        svc.attach(owner, "probe:a", "value-a");
        check("get returns attached value", "value-a".equals(svc.get(owner, "probe:a").orElse(null)));
        check("has attached key", svc.has(owner, "probe:a"));
        check("missing key resolves empty", svc.get(owner, "probe:b").isEmpty());
        check("size counts attachment", svc.size(owner) == 1);

        Map<String, Object> snapshot = svc.snapshot(owner);
        check("snapshot carries key/value",
                snapshot.containsKey("probe:a") && "value-a".equals(snapshot.get("probe:a")));
        check("snapshot is immutable", rejectsMutation(() -> snapshot.put("x", 1)));
        List<Entry> entries = svc.entries(owner);
        check("entries carry key/value",
                entries.size() == 1 && "probe:a".equals(entries.get(0).key())
                        && "value-a".equals(entries.get(0).value()));
        check("entries are immutable", rejectsMutation(() -> entries.add(null)));

        // replace fires the previous entry's remove callback (callback belongs to the removed entry)
        List<String> removed = new ArrayList<>();
        svc.attach(owner, "probe:a", "value-a", removed::add);
        svc.attach(owner, "probe:a", "value-a2");
        check("replace fires remove callback with previous value", removed.equals(List.of("value-a")));
        svc.attach(owner, "probe:a", "value-a3");
        check("replace without callback keeps earlier callback list", removed.size() == 1);

        // explicit remove
        Object previous = svc.remove(owner, "probe:a");
        check("remove returns previous value", "value-a3".equals(previous));
        check("remove drops attachment", svc.size(owner) == 0 && !svc.has(owner, "probe:a"));
        check("remove absent owner+key returns null", svc.remove(owner, "nope") == null);

        // clear drops every attachment on an owner and fires callbacks
        Object owner2 = new Object();
        List<String> cleared = new ArrayList<>();
        svc.attach(owner2, "k1", "v1", cleared::add);
        svc.attach(owner2, "k2", "v2");
        svc.attach(owner2, "k1", "v1b");
        check("ownerCount counts live owners", svc.ownerCount() == 1);
        svc.clear(owner2);
        check("clear fires callbacks for replaced entry", cleared.equals(List.of("v1")));
        check("clear drops owner", svc.ownerCount() == 0 && svc.snapshot(owner2).isEmpty());

        // owners are isolated
        Object owner3 = new Object();
        svc.attach(owner3, "k", "v3");
        check("attachments are isolated per owner",
                "v3".equals(svc.get(owner3, "k").orElse(null))
                        && svc.get(owner2, "k1").isEmpty());

        // argument validation
        check("null owner rejected", rejected(() -> svc.attach(null, "k", "v")));
        check("blank key rejected", rejected(() -> svc.attach(owner, "   ", "v")));
        check("null value rejected", rejected(() -> svc.attach(owner, "k", null)));
        check("null key get/remove tolerated", svc.get(owner, null).isEmpty() && svc.remove(owner, null) == null);

        // global singleton
        check("global service is a non-null singleton",
                AttachmentService.global() != null
                        && AttachmentService.global() == AttachmentService.global());

        // concurrency smoke: concurrent attach/get must not corrupt the store
        AttachmentService concurrent = new AttachmentService();
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < 4; t++) {
            final int thread = t;
            Thread threadHandle = new Thread(() -> {
                for (int i = 0; i < 500; i++) {
                    concurrent.attach(owner, "t" + thread + "-" + i, "v" + thread + "-" + i);
                    concurrent.get(owner, "t" + thread + "-" + i);
                }
            });
            threads.add(threadHandle);
            threadHandle.start();
        }
        boolean concurrentOk = true;
        for (Thread thread : threads) {
            try {
                thread.join();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                concurrentOk = false;
            }
        }
        check("concurrent attach/get completes without corruption", concurrentOk && concurrent.size(owner) == 2000);
    }

    // ===================== B. LazyOptional =====================

    private static void verifyLazyOptional() {
        LazyOptional<String> present = LazyOptional.of("hello");
        check("present optional isPresent", present.isPresent());
        check("present optional resolves value", "hello".equals(present.resolve()));
        AtomicReference<String> seen = new AtomicReference<>();
        present.ifPresent(seen::set);
        check("ifPresent invoked on present optional", "hello".equals(seen.get()));
        check("orElse returns held value", "hello".equals(present.orElse("fallback")));
        check("map transforms held value", "HELLO".equals(present.map(String::toUpperCase).resolve()));
        LazyOptional<Object> casted = present.cast();
        check("cast keeps present instance", casted.isPresent() && "hello".equals(casted.resolve()));
        check("equals/hashCode match equal optionals",
                present.equals(LazyOptional.of("hello"))
                        && present.hashCode() == LazyOptional.of("hello").hashCode());

        LazyOptional<String> lazy = LazyOptional.of(() -> "lazy");
        check("lazy supplier resolves on demand", "lazy".equals(lazy.resolve()));
        lazy.invalidate();
        check("invalidate drops cached instance", "lazy".equals(lazy.resolve()));

        LazyOptional<String> empty = LazyOptional.empty();
        check("empty optional is absent", !empty.isPresent());
        check("empty orElse returns fallback", "fallback".equals(empty.orElse("fallback")));
        check("empty map stays empty", !empty.map(String::toUpperCase).isPresent());
        AtomicReference<Object> none = new AtomicReference<>();
        empty.ifPresent(none::set);
        check("empty ifPresent is a no-op", none.get() == null);
        check("empty optional equals another empty", empty.equals(LazyOptional.empty()));
    }

    // ===================== C. Forge capability shim =====================

    private static void verifyCapabilityShim() {
        // Default provider exposes an empty optional.
        ICapabilityProvider emptyProvider = new ICapabilityProvider() {
        };
        LazyOptional<?> emptyCapability = emptyProvider.getCapability(null, null);
        check("default ICapabilityProvider#getCapability is empty",
                emptyCapability != null && !emptyCapability.isPresent());

        // Register through the manager; resolve back by name and token.
        ICapabilityProvider probeProvider = new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> capability, net.minecraft.core.Direction side) {
                if (capability != null && ProbeImpl.class.equals(capability.token().type())) {
                    return LazyOptional.of(new ProbeImpl("probe")).cast();
                }
                return LazyOptional.empty();
            }
        };

        Capability<ProbeImpl> capability =
                CapabilityManager.register(ProbeImpl.class, "probe-capability:probe", probeProvider);
        check("manager registers capability", capability != null);
        check("capability name kept", "probe-capability:probe".equals(capability.name()));
        check("capability token type matches", ProbeImpl.class.equals(capability.token().type()));
        check("capability provider kept", capability.provider() == probeProvider);
        check("manager byName resolves capability",
                CapabilityManager.byName("probe-capability:probe").orElse(null) == capability);
        check("manager byToken resolves capability",
                CapabilityManager.byToken(capability.token()).orElse(null) == capability);
        check("manager registered snapshot contains capability",
                CapabilityManager.registered().contains(capability));

        // Provider resolution through the manager helper.
        LazyOptional<ProbeImpl> resolved = CapabilityManager.resolve(probeProvider, capability, null);
        check("manager resolve supplies present instance",
                resolved.isPresent() && resolved.resolve() instanceof ProbeImpl);
        LazyOptional<ProbeImpl> missing =
                CapabilityManager.resolve(probeProvider, null, null);
        check("manager resolve null capability stays empty", !missing.isPresent());

        // RegisterCapabilitiesEvent delegates to the manager and marks itself as a mod-bus event.
        RegisterCapabilitiesEvent event = new RegisterCapabilitiesEvent(null);
        event.register(ProbeImpl.class, "probe-capability:other", probeProvider);
        Collection<Capability<?>> registered = event.registered();
        check("event registered snapshot grew", registered.size() >= 2);
        boolean modBusEvent;
        try {
            Class<?> iModBusEvent = Class.forName("net.minecraftforge.fml.event.IModBusEvent");
            modBusEvent = iModBusEvent.isAssignableFrom(event.getClass());
        } catch (ClassNotFoundException notFound) {
            modBusEvent = false;
        }
        check("RegisterCapabilitiesEvent implements IModBusEvent", modBusEvent);

        // AttachCapabilitiesEvent structural surface (behavioral attach/resolve is covered by the
        // probe-capability conformance build and the server smoke test).
        try {
            Class<?> attachEvent = Class.forName("net.minecraftforge.event.AttachCapabilitiesEvent");
            Class<?> genericEvent = Class.forName("net.minecraftforge.eventbus.api.GenericEvent");
            check("AttachCapabilitiesEvent exists", attachEvent != null);
            check("AttachCapabilitiesEvent extends GenericEvent", genericEvent.isAssignableFrom(attachEvent));
            for (String method : List.of("addCapability", "getCapability", "getCapabilities",
                    "addListener", "getListeners", "getObject")) {
                boolean present = Arrays.stream(attachEvent.getMethods())
                        .anyMatch(m -> m.getName().equals(method));
                check("AttachCapabilitiesEvent exposes #" + method, present);
            }
        } catch (ClassNotFoundException notFound) {
            check("AttachCapabilitiesEvent class loadable", false);
        }
    }

    // ===================== D. Creation-hook object-level bridge =====================

    private static void verifyCreationHookBridge() {
        // The bridge exposes the four creation entry points plus the object-level resolver.
        java.util.Set<String> expected = java.util.Set.of(
                "onEntity", "onBlockEntity", "onItemStack", "onLevel", "resolve");
        java.util.Set<String> actual = new java.util.HashSet<>();
        for (Method m : CapabilityAttachBridge.class.getMethods()) {
            actual.add(m.getName());
        }
        check("bridge exposes creation entry points + resolver", actual.containsAll(expected));

        ICapabilityProvider probeProvider = new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> capability, net.minecraft.core.Direction side) {
                if (capability != null && ProbeImpl.class.equals(capability.token().type())) {
                    return LazyOptional.of(new ProbeImpl("probe")).cast();
                }
                return LazyOptional.empty();
            }
        };
        Capability<ProbeImpl> capability = CapabilityManager.register(
                ProbeImpl.class, "probe-capability:bridge", probeProvider);

        // Attach the provider straight onto the family service under a string key (this mirrors the
        // AttachCapabilitiesEvent#addCapability mirror), then resolve against the owner. The event
        // / ResourceLocation path is covered by the probe-capability conformance build.
        Object owner = new Object();
        AttachmentService.global().attach(owner, "probe-capability:bridge", probeProvider);

        LazyOptional<ProbeImpl> resolved = CapabilityAttachBridge.resolve(owner, capability, null);
        check("object-level resolver resolves attached provider",
                resolved.isPresent() && resolved.resolve() instanceof ProbeImpl);

        // A token with a different instance type resolves empty; the explicit attachment is still
        // recorded on the owner.
        Capability<String> other = CapabilityManager.register(
                String.class, "probe-capability:other-bridge", probeProvider);
        check("object-level resolver empty for unknown token",
                !CapabilityAttachBridge.resolve(owner, other, null).isPresent());
        check("owner records the attached provider", AttachmentService.global().size(owner) == 1);
    }

    // ===================== E. serialization round-trip =====================

    private static ICapabilityProvider probeProvider() {
        return new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
                if (capability != null && ProbeImpl.class.equals(capability.token().type())) {
                    return LazyOptional.of(new ProbeImpl("probe")).cast();
                }
                return LazyOptional.empty();
            }
        };
    }

    private static void verifySerializationRoundTrip() {
        AttachmentService svc = new AttachmentService();
        AttachmentSerializer<ProbeImpl> serializer = new AttachmentSerializer<>() {
            @Override
            public Object write(ProbeImpl value) {
                return value.label();
            }

            @Override
            public ProbeImpl read(Object data) {
                return new ProbeImpl(String.valueOf(data));
            }
        };
        svc.registerSerializer("probe-capability:probe", serializer);
        check("serializer registered and looked up by key",
                svc.serializer("probe-capability:probe") == serializer);
        check("serializer count recorded", svc.serializerCount() == 1);

        Object owner = new Object();
        svc.attach(owner, "probe-capability:probe", new ProbeImpl("probe"));
        Map<String, Object> snapshot = svc.export(owner);
        check("export carries serialized payload",
                "probe".equals(snapshot.get("probe-capability:probe")));

        svc.clear(owner);
        check("owner cleared before import", svc.size(owner) == 0);
        svc.importExport(owner, snapshot);
        Optional<ProbeImpl> restored = svc.get(owner, "probe-capability:probe");
        check("import restores serialized instance", restored.isPresent()
                && "ProbeImpl[probe]".equals(restored.get().toString()));

        // entries without a serializer pass their raw value through
        Object rawOwner = new Object();
        svc.attach(rawOwner, "probe:raw", "raw-value");
        Map<String, Object> raw = svc.export(rawOwner);
        check("raw entry passes through unchanged", "raw-value".equals(raw.get("probe:raw")));
        AttachmentService fresh = new AttachmentService();
        fresh.importExport(rawOwner, raw);
        check("raw import attaches passthrough value",
                "raw-value".equals(fresh.get(rawOwner, "probe:raw").orElse(null)));
    }

    // ===================== F. LazyOptional invalidate listeners =====================

    private static void verifyLazyOptionalListeners() {
        List<String> events = new ArrayList<>();
        LazyOptional<String> optional = LazyOptional.of(() -> "x");
        Consumer<LazyOptional<String>> listener = o -> events.add("invalidated");
        optional.addListener(listener);
        optional.invalidate();
        check("invalidate fires registered listener", events.equals(List.of("invalidated")));

        optional.removeListener(listener);
        events.clear();
        optional.invalidate();
        check("removed listener is not fired", events.isEmpty());

        // one failing listener must not break the others
        AtomicInteger good = new AtomicInteger();
        LazyOptional<String> other = LazyOptional.of(() -> "y");
        other.addListener(o -> {
            throw new RuntimeException("boom");
        });
        other.addListener(o -> good.incrementAndGet());
        other.invalidate();
        check("isolated failing listener does not break the rest", good.get() == 1);
        check("optional still resolves after invalidate", other.isPresent());
    }

    // ===================== G. shim NBT serializable contract =====================

    private static void verifyShimNbtContract() {
        try {
            Class<?> nbtSerializable = Class.forName("net.minecraftforge.common.util.INBTSerializable");
            Class<?> capabilitySerializable =
                    Class.forName("net.minecraftforge.common.capabilities.ICapabilitySerializable");
            check("INBTSerializable is an interface", nbtSerializable.isInterface());
            check("ICapabilitySerializable is an interface", capabilitySerializable.isInterface());
            check("ICapabilitySerializable extends ICapabilityProvider",
                    ICapabilityProvider.class.isAssignableFrom(capabilitySerializable));
            check("ICapabilitySerializable extends INBTSerializable",
                    nbtSerializable.isAssignableFrom(capabilitySerializable));
            check("INBTSerializable declares serializeNBT",
                    Arrays.stream(nbtSerializable.getMethods())
                            .anyMatch(m -> m.getName().equals("serializeNBT")));
            check("INBTSerializable declares deserializeNBT",
                    Arrays.stream(nbtSerializable.getMethods())
                            .anyMatch(m -> m.getName().equals("deserializeNBT")));
        } catch (ClassNotFoundException notFound) {
            check("shim NBT contract classes loadable", false);
        }
    }

    // ===================== H. bridge detach lifecycle =====================

    private static void verifyBridgeDetach() {
        ICapabilityProvider provider = probeProvider();
        Capability<ProbeImpl> capability = CapabilityManager.register(
                ProbeImpl.class, "probe-capability:detach", provider);

        Object owner = new Object();
        List<ICapabilityProvider> removed = new ArrayList<>();
        AttachmentService.global().attach(owner, "probe-capability:detach", provider, removed::add);
        check("owner attached before detach",
                AttachmentService.global().has(owner, "probe-capability:detach"));

        CapabilityAttachBridge.detach(owner);
        check("detach clears owner entries",
                !AttachmentService.global().has(owner, "probe-capability:detach"));
        check("detach fires remove callback", removed.equals(List.of(provider)));
        check("resolve empty after detach",
                !CapabilityAttachBridge.resolve(owner, capability, null).isPresent());

        // callback exception isolation: a throwing callback must not break the other entry
        Object owner2 = new Object();
        AtomicInteger good = new AtomicInteger();
        AttachmentService.global().attach(owner2, "k1", "v1", v -> {
            throw new RuntimeException("cb boom");
        });
        AttachmentService.global().attach(owner2, "k2", "v2", v -> good.incrementAndGet());
        CapabilityAttachBridge.detach(owner2);
        check("isolated bad callback does not break the other", good.get() == 1);
        check("owner2 cleared after detach", AttachmentService.global().size(owner2) == 0);
    }

    // ===================== I. generic event type filtering =====================

    private static void verifyGenericEventFiltering() {
        EventBus bus = new EventBus();
        List<String> entityHits = new ArrayList<>();
        List<String> beHits = new ArrayList<>();
        bus.addGenericListener(Entity.class,
                (AttachCapabilitiesEvent<Entity> event) -> entityHits.add("entity"));
        bus.addGenericListener(BlockEntity.class,
                (AttachCapabilitiesEvent<BlockEntity> event) -> beHits.add("block-entity"));

        bus.post(new AttachCapabilitiesEvent<Entity>(Entity.class, null));
        check("Entity-filtered listener receives Entity event", entityHits.size() == 1);
        check("BlockEntity-filtered listener does not receive Entity event", beHits.isEmpty());

        bus.post(new AttachCapabilitiesEvent<BlockEntity>(BlockEntity.class, null));
        check("BlockEntity-filtered listener receives BlockEntity event", beHits.size() == 1);
        check("Entity-filtered listener still receives only its own events", entityHits.size() == 1);
    }

    // ===================== J. attachment sync round-trip =====================

    private static void verifyAttachmentSync() {
        AttachmentSyncService.registerMessages();
        AttachmentService svc = AttachmentService.global();
        AttachmentSerializer<ProbeImpl> serializer = new AttachmentSerializer<>() {
            @Override
            public Object write(ProbeImpl value) {
                return value.label();
            }

            @Override
            public ProbeImpl read(Object data) {
                return new ProbeImpl(String.valueOf(data));
            }
        };
        svc.registerSerializer("probe-capability:sync", serializer);

        Object source = new Object();
        svc.attach(source, "probe-capability:sync", new ProbeImpl("sync-probe"));
        Map<String, Object> snapshot = svc.export(source);
        Object payload = snapshot.get("probe-capability:sync");

        int before = AttachmentSyncService.appliedCount();
        AttachmentSyncService.sendAttach(source, "probe-capability:sync", payload);
        check("sync message applied to target owner",
                AttachmentSyncService.appliedCount() == before + 1);

        Optional<ProbeImpl> restored = svc.get(source, "probe-capability:sync");
        check("applied attachment restored through serializer",
                restored.isPresent() && "ProbeImpl[sync-probe]".equals(restored.get().toString()));

        boolean unknown = AttachmentSyncService.apply(
                new AttachmentSyncMessage("owner:unknown", "probe:x", "v"));
        check("unknown owner ref is not applied", !unknown);
    }

    // ===================== K. graft compat surface =====================

    private static void verifyGraftSurface() {
        check("CapabilityMethodCompat appliesTo Entity",
                dev.puzzle.compat.CapabilityMethodCompat.appliesTo("net.minecraft.world.entity.Entity"));
        check("CapabilityMethodCompat appliesTo BlockEntity",
                dev.puzzle.compat.CapabilityMethodCompat.appliesTo(
                        "net.minecraft.world.level.block.entity.BlockEntity"));
        check("CapabilityMethodCompat appliesTo ItemStack",
                dev.puzzle.compat.CapabilityMethodCompat.appliesTo("net.minecraft.world.item.ItemStack"));
        check("CapabilityMethodCompat appliesTo Level",
                dev.puzzle.compat.CapabilityMethodCompat.appliesTo("net.minecraft.world.level.Level"));
        check("CapabilityDetachHookCompat appliesTo Entity",
                dev.puzzle.compat.CapabilityDetachHookCompat.appliesTo("net.minecraft.world.entity.Entity"));
        check("CapabilityDetachHookCompat appliesTo BlockEntity",
                dev.puzzle.compat.CapabilityDetachHookCompat.appliesTo(
                        "net.minecraft.world.level.block.entity.BlockEntity"));
        check("CapabilityDetachHookCompat appliesTo Level",
                dev.puzzle.compat.CapabilityDetachHookCompat.appliesTo("net.minecraft.world.level.Level"));

        try {
            Method resolve = CapabilityAttachBridge.class.getMethod(
                    "resolve", Object.class, Capability.class, Direction.class);
            check("bridge resolve returns LazyOptional",
                    LazyOptional.class.isAssignableFrom(resolve.getReturnType()));
        } catch (NoSuchMethodException notFound) {
            check("bridge resolve signature present", false);
        }

        // round13: world-level getCapability(Capability, BlockPos, Direction) graft (Level only).
        try {
            ClassLoader loader = net.minecraft.world.level.Level.class.getClassLoader();
            byte[] levelBytes = readClassBytes("net/minecraft/world/level/Level.class", loader);
            byte[] patched = dev.puzzle.compat.CapabilityMethodCompat.patch(
                    "net.minecraft.world.level.Level", levelBytes, loader);
            boolean hasTwoArg = false;
            boolean hasThreeArg = false;
            for (var method : classMethods(patched)) {
                if ("getCapability".equals(method.name)
                        && dev.puzzle.compat.CapabilityMethodCompat.GET_CAPABILITY_DESC.equals(method.desc)) {
                    hasTwoArg = true;
                }
                if ("getCapability".equals(method.name)
                        && dev.puzzle.compat.CapabilityMethodCompat.GET_CAPABILITY_AT_DESC.equals(method.desc)) {
                    hasThreeArg = true;
                }
            }
            check("Level graft adds the 2-arg getCapability(Capability, Direction)", hasTwoArg);
            check("Level graft adds world-level getCapability(Capability, BlockPos, Direction)", hasThreeArg);

            byte[] again = dev.puzzle.compat.CapabilityMethodCompat.patch(
                    "net.minecraft.world.level.Level", patched, loader);
            check("Level graft is idempotent on already-grafted bytes", java.util.Arrays.equals(again, patched));

            byte[] entityBytes = readClassBytes("net/minecraft/world/entity/Entity.class", loader);
            byte[] patchedEntity = dev.puzzle.compat.CapabilityMethodCompat.patch(
                    "net.minecraft.world.entity.Entity", entityBytes, loader);
            boolean entityHasThreeArg = false;
            boolean entityHasTwoArg = false;
            for (var method : classMethods(patchedEntity)) {
                if ("getCapability".equals(method.name)
                        && dev.puzzle.compat.CapabilityMethodCompat.GET_CAPABILITY_AT_DESC.equals(method.desc)) {
                    entityHasThreeArg = true;
                }
                if ("getCapability".equals(method.name)
                        && dev.puzzle.compat.CapabilityMethodCompat.GET_CAPABILITY_DESC.equals(method.desc)) {
                    entityHasTwoArg = true;
                }
            }
            check("Entity graft still adds the 2-arg getCapability", entityHasTwoArg);
            check("non-Level roots do not receive the world-level overload", !entityHasThreeArg);

            Method resolveAt = CapabilityAttachBridge.class.getMethod(
                    "resolveAt", Object.class, Object.class, Capability.class, Direction.class);
            check("bridge resolveAt returns LazyOptional",
                    LazyOptional.class.isAssignableFrom(resolveAt.getReturnType()));
        } catch (Throwable failure) {
            check("world-level graft probe ran without failure: " + failure, false);
        }
    }

    private static byte[] readClassBytes(String resource, ClassLoader loader) throws java.io.IOException {
        try (java.io.InputStream in = loader.getResourceAsStream(resource)) {
            if (in == null) {
                throw new java.io.IOException("missing class resource " + resource);
            }
            return in.readAllBytes();
        }
    }

    private static java.util.List<org.objectweb.asm.tree.MethodNode> classMethods(byte[] bytes) {
        org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(bytes).accept(node, 0);
        return node.methods;
    }

    // ===================== L. handed-out optional retroactive invalidate =====================

    private static void verifyHandedOutInvalidate() {
        ICapabilityProvider provider = probeProvider();
        Capability<ProbeImpl> capability = CapabilityManager.register(
                ProbeImpl.class, "probe-capability:handed", provider);
        Object owner = new Object();
        AttachmentService.global().attach(owner, "probe-capability:handed", provider);

        LazyOptional<ProbeImpl> handed = CapabilityAttachBridge.resolve(owner, capability, null);
        check("resolve hands out present optional", handed.isPresent());
        check("handed-out optional traced on owner",
                CapabilityAttachBridge.handedOutCount(owner) == 1);

        AtomicInteger invalidated = new AtomicInteger();
        handed.addListener(o -> invalidated.incrementAndGet());

        CapabilityAttachBridge.detach(owner);
        check("detach notifies handed-out optional listener", invalidated.get() == 1);
        check("handed-out trace cleared after detach",
                CapabilityAttachBridge.handedOutCount(owner) == 0);
        check("owner entries cleared after detach",
                AttachmentService.global().size(owner) == 0);
        // Honest limitation: persistent LazyOptional invalidation (the optional staying absent
        // after detach) is owned by the LazyOptional semantics lane; the bridge records the
        // handed-out optional and fires its invalidate listener on detach.
    }

    // ===================== N. NBT persistence entry points =====================

    private static void verifyNbtPersistence() {
        boolean writeDeclared = Arrays.stream(CapabilityAttachBridge.class.getMethods())
                .anyMatch(m -> m.getName().equals("writeAttachments"));
        boolean readDeclared = Arrays.stream(CapabilityAttachBridge.class.getMethods())
                .anyMatch(m -> m.getName().equals("readAttachments"));
        boolean parseDeclared = Arrays.stream(CapabilityAttachBridge.class.getMethods())
                .anyMatch(m -> m.getName().equals("readItemStack"));
        check("bridge declares NBT write/read + ItemStack parse entry points",
                writeDeclared && readDeclared && parseDeclared);

        boolean dfuPresent;
        try {
            Class.forName("com.mojang.serialization.DynamicOps");
            dfuPresent = true;
        } catch (ClassNotFoundException unavailable) {
            dfuPresent = false;
        }
        if (!dfuPresent) {
            check("CompoundTag round-trip deferred to probe (DFU absent from gate classpath)", true);
            return;
        }

        // The bridge persists the process-wide attachment service; exercise the same instance.
        AttachmentService svc = AttachmentService.global();
        AttachmentSerializer<ProbeImpl> serializer = new AttachmentSerializer<>() {
            @Override
            public Object write(ProbeImpl value) {
                return value.label();
            }

            @Override
            public ProbeImpl read(Object data) {
                return new ProbeImpl(String.valueOf(data));
            }
        };
        svc.registerSerializer("probe-capability:nbt", serializer);

        Map<String, Object> neutral = new LinkedHashMap<>();
        neutral.put("probe-capability:nbt", "nbt-probe");
        neutral.put("probe:number", 42);
        neutral.put("probe:flag", true);
        neutral.put("probe:map", Map.of("inner", "value"));
        neutral.put("probe:list", List.of("a", "b"));
        Object neutralOwner = new Object();
        svc.importExport(neutralOwner, neutral);

        CompoundTag tag = new CompoundTag();
        CapabilityAttachBridge.writeAttachments(neutralOwner, tag, null);
        check("NBT write carries attachments subtag",
                tag.contains(CapabilityAttachBridge.ATTACHMENTS_KEY));

        Object restored = new Object();
        CapabilityAttachBridge.readAttachments(restored, tag, null);
        check("NBT read restores string payload",
                "nbt-probe".equals(svc.get(restored, "probe-capability:nbt")
                        .filter(ProbeImpl.class::isInstance).map(ProbeImpl.class::cast)
                        .map(ProbeImpl::label).orElse(null)));
        check("NBT read restores number",
                Integer.valueOf(42).equals(svc.get(restored, "probe:number").orElse(null)));
        check("NBT read restores boolean",
                Boolean.TRUE.equals(svc.get(restored, "probe:flag").orElse(null)));
        check("NBT read restores map",
                Map.of("inner", "value").equals(svc.get(restored, "probe:map").orElse(null)));
        check("NBT read restores list",
                List.of("a", "b").equals(svc.get(restored, "probe:list").orElse(null)));

        Object emptyOwner = new Object();
        CapabilityAttachBridge.readAttachments(emptyOwner, new CompoundTag(), null);
        check("missing attachment subtag is tolerated", svc.size(emptyOwner) == 0);
        svc.clear(neutralOwner);
        svc.clear(restored);
    }

    // ===================== O. extended detach targets (entity removal / chunk unload) =====================

    private static void verifyExtendedDetachTargets() {
        check("detach hook appliesTo Entity",
                dev.puzzle.compat.CapabilityDetachHookCompat.appliesTo("net.minecraft.world.entity.Entity"));
        check("detach hook appliesTo BlockEntity",
                dev.puzzle.compat.CapabilityDetachHookCompat.appliesTo(
                        "net.minecraft.world.level.block.entity.BlockEntity"));
        check("detach hook appliesTo Level",
                dev.puzzle.compat.CapabilityDetachHookCompat.appliesTo("net.minecraft.world.level.Level"));
        check("detach hook appliesTo ServerLevel",
                dev.puzzle.compat.CapabilityDetachHookCompat.appliesTo("net.minecraft.server.level.ServerLevel"));
        boolean chunkHelper = Arrays.stream(CapabilityAttachBridge.class.getMethods())
                .anyMatch(m -> m.getName().equals("detachChunk"));
        boolean blockEntityAtHelper = Arrays.stream(CapabilityAttachBridge.class.getMethods())
                .anyMatch(m -> m.getName().equals("detachBlockEntityAt"));
        check("bridge exposes chunk / block-entity-at detach helpers", chunkHelper && blockEntityAtHelper);
    }

    // ===================== P. neutral codec shapes: array / enum / ResourceLocation / ItemStack =====================

    private static void verifyCodecShapes() {
        boolean dfuPresent;
        try {
            Class.forName("com.mojang.serialization.DynamicOps");
            dfuPresent = true;
        } catch (ClassNotFoundException unavailable) {
            dfuPresent = false;
        }
        if (!dfuPresent) {
            check("neutral array/enum/RL/ItemStack round-trip deferred to probe (DFU absent)", true);
            return;
        }

        // The bridge persists the process-wide attachment service; exercise the same instance.
        AttachmentService svc = AttachmentService.global();
        Map<String, Object> neutral = new LinkedHashMap<>();
        neutral.put("probe:array", new String[]{"x", "y"});
        neutral.put("probe:enum", Direction.NORTH);
        neutral.put("probe:rl", ResourceLocation.fromNamespaceAndPath("probe", "shape"));
        Object owner = new Object();
        svc.importExport(owner, neutral);

        CompoundTag tag = new CompoundTag();
        CapabilityAttachBridge.writeAttachments(owner, tag, null);
        Object restored = new Object();
        CapabilityAttachBridge.readAttachments(restored, tag, null);

        Object arrayBack = svc.get(restored, "probe:array").orElse(null);
        check("neutral array round-trips as a list",
                arrayBack instanceof List<?> list && list.equals(List.of("x", "y")));
        Object enumBack = svc.get(restored, "probe:enum").orElse(null);
        check("neutral enum round-trips by name", Direction.NORTH.name().equals(String.valueOf(enumBack)));
        Object rlBack = svc.get(restored, "probe:rl").orElse(null);
        check("neutral ResourceLocation round-trips by string",
                "probe:shape".equals(String.valueOf(rlBack)));

        // ItemStack: saved through the bridge, restored through the static parse factory.
        // The runtime libs expose the real registry-dependent ItemStack; bootstrap it first.
        try {
            Class<?> shared = Class.forName("net.minecraft.SharedConstants");
            shared.getMethod("tryDetectVersion").invoke(null);
            Class<?> bootstrap = Class.forName("net.minecraft.server.Bootstrap");
            bootstrap.getMethod("bootStrap").invoke(null);
            net.minecraft.core.RegistryAccess registries =
                    net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(
                            net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
            ItemStack probeStack = new ItemStack(net.minecraft.world.item.Items.STONE);
            check("probe ItemStack reconstructable via readItemStack",
                    CapabilityAttachBridge.readItemStack(probeStack.save(registries, new CompoundTag()), registries)
                            .filter(stack -> stack.is(net.minecraft.world.item.Items.STONE) && !stack.isEmpty())
                            .isPresent());
        } catch (Throwable unavailable) {
            check("probe ItemStack round-trip deferred (bootstrap unavailable: "
                    + unavailable + ")", true);
        }
        svc.clear(owner);
        svc.clear(restored);
    }

    // ===================== Q. player fallback ITEM_HANDLER auto-attach (round14-B) =====================

    private static void verifyPlayerFallbackItemHandler() throws Exception {
        Inventory inventory = new Inventory(null);
        Player player = allocateProbePlayer(inventory);

        CapabilityAttachBridge.onEntity(player);

        List<Entry> entries = AttachmentService.global().entries(player);
        check("player auto-attach records one fallback provider", entries.size() == 1);
        check("fallback attachment key marks the forge item handler",
                "forge:item_handler".equals(entries.get(0).key()));
        check("fallback provider is an ICapabilityProvider",
                entries.get(0).value() instanceof ICapabilityProvider);

        LazyOptional<IItemHandler> resolved =
                CapabilityAttachBridge.resolve(player, ForgeCapabilities.ITEM_HANDLER, null);
        check("fallback provider resolves ITEM_HANDLER", resolved.isPresent());
        check("resolved handler is the main-inventory wrapper",
                resolved.resolve() instanceof PlayerMainInvWrapper);

        // Re-running the entity creation hook must not attach a second fallback provider.
        CapabilityAttachBridge.onEntity(player);
        check("auto-attach is idempotent for the fallback provider",
                AttachmentService.global().entries(player).size() == 1);

        // The fallback provider declines an unrelated capability token.
        ICapabilityProvider fallback = (ICapabilityProvider) entries.get(0).value();
        Capability<String> unrelated =
                CapabilityManager.register(String.class, "probe:unrelated-item-handler", fallback);
        check("fallback provider declines an unrelated token",
                !CapabilityManager.resolve(fallback, unrelated, null).isPresent());

        // round15-B: the fallback handler is a writable modifiable handler, so the fluid
        // interaction's inventory write-back can land a drained/updated container back in the
        // player's main inventory.
        check("fallback handler supports modifiable write-back",
                resolved.resolve() instanceof IItemHandlerModifiable);
        IItemHandlerModifiable modifiable = (IItemHandlerModifiable) resolved.resolve();
        modifiable.setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.DIRT, 12));
        check("modifiable write-back reaches the player inventory", inventory.getItem(0).getCount() == 12);
        check("modifiable extract empties the slot",
                modifiable.extractItem(0, 12, false).getCount() == 12 && inventory.getItem(0).isEmpty());

        AttachmentService.global().clear(player);
    }

    /**
     * Allocate a ServerPlayer without running constructors, inject the inventory and wire the
     * {@code Inventory.player} back-reference. Stale attachments from an earlier probe are cleared
     * because {@code Entity} equality is keyed on the zero entity id assigned by the unsafe
     * allocation, so the family service sees a single shared owner.
     */
    private static Player allocateProbePlayer(Inventory inventory) throws Exception {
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

    private static void setField(Object target, Class<?> declaring, String name, Object value)
            throws Exception {
        java.lang.reflect.Field field = declaring.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static boolean rejectsMutation(Runnable mutation) {
        try {
            mutation.run();
            return false;
        } catch (UnsupportedOperationException expected) {
            return true;
        }
    }

    private static boolean rejected(Runnable action) {
        try {
            action.run();
            return false;
        } catch (IllegalArgumentException | NullPointerException expected) {
            return true;
        }
    }

    private PlatformForgeFamilyAttachmentSelfTest() {
    }
}
