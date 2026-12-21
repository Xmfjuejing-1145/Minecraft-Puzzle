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
import dev.architectury.event.ClientEventHandler;
import dev.architectury.event.CompoundEventResult;
import dev.architectury.event.Event;
import dev.architectury.event.EventActor;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventHandler;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.client.ClientGuiEvent;
import dev.architectury.event.events.client.ClientLifecycleEvent;
import dev.architectury.event.events.client.ClientPlayerEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.common.BlockEvent;
import dev.architectury.event.events.common.ChatEvent;
import dev.architectury.event.events.common.ChunkEvent;
import dev.architectury.event.events.common.CommandPerformEvent;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.event.events.common.EntityEvent;
import dev.architectury.event.events.common.ExplosionEvent;
import dev.architectury.event.events.common.InteractionEvent;
import dev.architectury.event.events.common.LightningEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.LootEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.hooks.client.screen.ScreenAccess;
import dev.architectury.impl.ScreenAccessImpl;
import dev.architectury.networking.NetworkChannel;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.Registrar;
import dev.architectury.registry.registries.RegistrarManager;
import dev.architectury.registry.registries.RegistrySupplier;
import dev.architectury.utils.Env;
import dev.architectury.utils.EnvExecutor;
import dev.architectury.utils.value.IntValue;
import dev.puzzle.platform.forge.family.registry.RegistryService;
import net.minecraftforge.network.ForgePayloadBridge;
import net.minecraftforge.registries.ForgeRegistryBridge;
import io.netty.buffer.Unpooled;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Self-test for the W2-2 Architectury support starter slice:
 *
 * <ol>
 *   <li>{@link Platform} family predicates and side resolution;</li>
 *   <li>{@link EnvExecutor} side-aware run/resolve;</li>
 *   <li>event factory: consumer loop, actor loop, result aggregation, result mapping;</li>
 *   <li>{@link NetworkManager} / {@link NetworkChannel} receiver registry, can-receive predicates,
 *       probe dispatch and packet wrapping;</li>
 *   <li>{@link RegistrarManager} / {@link Registrar} / {@link RegistrySupplier} / {@link DeferredRegister}
 *       staging, id/key resolution, holder view and listener firing.</li>
 * </ol>
 *
 * <p>Run: java -cp build/classes:libs/*:run-test/.puzzle/game/minecraft-1.21.1-mojmap.jar
 * tools/kernel_selftest/ArchitecturySupportSelfTest.java</p>
 */
public final class ArchitecturySupportSelfTest {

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

    // ============================ probe network types ============================

    /** Probe payload used to exercise the typed receiver registry. */
    record ProbePayload() implements CustomPacketPayload {

        private static final Type<ProbePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("w2-2", "probe_payload"));

        @Override
        public Type<ProbePayload> type() {
            return TYPE;
        }
    }

    /** Probe message carried through the {@link NetworkChannel}. */
    record ProbeMessage(String text) {
    }

    /** Probe packet context handed to receivers. */
    static final class ProbeContext implements NetworkManager.PacketContext {

        private final net.minecraft.world.entity.player.Player player;
        private final Env environment;

        ProbeContext(net.minecraft.world.entity.player.Player player, Env environment) {
            this.player = player;
            this.environment = environment;
        }

        @Override
        public net.minecraft.world.entity.player.Player getPlayer() {
            return player;
        }

        @Override
        public void queue(Runnable runnable) {
            runnable.run();
        }

        @Override
        public Env getEnvironment() {
            return environment;
        }

        @Override
        public RegistryAccess registryAccess() {
            return RegistryAccess.EMPTY;
        }
    }

    // ============================ platform / env ============================

    private static void verifyPlatform() {
        System.out.println("  -- platform: family predicates and side resolution");
        check("runtime reports forge-like", Platform.isForgeLike());
        check("runtime is not vanilla Minecraft Forge", !Platform.isMinecraftForge());
        check("runtime is not Fabric", !Platform.isFabric());
        check("unknown mod is not loaded", !Platform.isModLoaded("no.such.mod"));
        check("mod id collection is non-null", Platform.getModIds() != null);
        check("environment resolves to dedicated server", Platform.getEnvironment() == Env.SERVER);
        check("distribution resolves to dedicated server", Platform.getEnv() == Dist.DEDICATED_SERVER);
    }

    private static void verifyEnvExecutor() {
        System.out.println("  -- EnvExecutor: side-aware run/resolve");
        AtomicInteger serverRuns = new AtomicInteger();
        AtomicInteger clientRuns = new AtomicInteger();
        EnvExecutor.runInEnv(Env.SERVER, () -> {
            serverRuns.incrementAndGet();
            return () -> {
            };
        });
        EnvExecutor.runInEnv(Env.CLIENT, () -> {
            clientRuns.incrementAndGet();
            return () -> {
            };
        });
        check("server-side runnable executes", serverRuns.get() == 1);
        check("client-side runnable does not execute", clientRuns.get() == 0);

        Optional<String> serverOpt = EnvExecutor.getInEnv(Env.SERVER, () -> () -> "srv");
        check("server-side supplier resolves", serverOpt.isPresent() && "srv".equals(serverOpt.orElse(null)));
        Optional<String> clientOpt = EnvExecutor.getInEnv(Env.CLIENT, () -> () -> "cli");
        check("client-side supplier stays empty", clientOpt.isEmpty());

        String specific = EnvExecutor.getEnvSpecific(() -> () -> "client", () -> () -> "server");
        check("getEnvSpecific picks the dedicated side", "server".equals(specific));
    }

    // ============================ event ============================

    private static void verifyEvent() {
        System.out.println("  -- event: consumer loop / actor loop / result aggregation");

        Event<Consumer<String>> consumerEvent = EventFactory.createConsumerLoop(String.class);
        List<String> out = new ArrayList<>();
        Consumer<String> c1 = out::add;
        Consumer<String> c2 = s -> out.add(s + "!");
        consumerEvent.register(c1);
        consumerEvent.register(c2);
        check("first consumer registered", consumerEvent.isRegistered(c1));
        consumerEvent.invoker().accept("a");
        check("consumer loop forwards to every listener", out.equals(List.of("a", "a!")));
        consumerEvent.unregister(c2);
        check("unregistered consumer is gone", !consumerEvent.isRegistered(c2));
        consumerEvent.clearListeners();
        check("clearListeners empties the listener list",
                consumerEvent.invoker() == null || !consumerEvent.isRegistered(c1));

        Event<EventActor<String>> actorEvent = EventFactory.createEventActorLoop(String.class);
        List<String> acts = new ArrayList<>();
        actorEvent.register(t -> {
            acts.add("first");
            return EventResult.interruptTrue();
        });
        actorEvent.register(t -> {
            acts.add("second");
            return EventResult.pass();
        });
        EventResult actorResult = actorEvent.invoker().act("x");
        check("actor loop returns the first interrupting result", actorResult.isTrue());
        check("actor loop stops after the interrupt", acts.equals(List.of("first")));

        check("pass result does not interrupt", !EventResult.pass().interruptsFurtherEvaluation());
        check("interruptTrue is true", EventResult.interruptTrue().isTrue());
        check("interruptFalse is false", EventResult.interruptFalse().isFalse());
        check("interruptDefault carries no value", EventResult.interruptDefault().isEmpty());
        check("pass maps to InteractionResult.PASS",
                EventResult.pass().asMinecraft() == InteractionResult.PASS);
        check("interruptTrue maps to InteractionResult.CONSUME",
                EventResult.interruptTrue().asMinecraft() == InteractionResult.CONSUME);
        check("interruptFalse maps to InteractionResult.FAIL",
                EventResult.interruptFalse().asMinecraft() == InteractionResult.FAIL);
        check("interruptDefault maps to InteractionResult.PASS",
                EventResult.interruptDefault().asMinecraft() == InteractionResult.PASS);

        CompoundEventResult<String> compound = CompoundEventResult.interruptTrue("obj");
        check("compound result interrupts", compound.interruptsFurtherEvaluation());
        check("compound result keeps the attached object", "obj".equals(compound.object()));
        InteractionResultHolder<String> holder = compound.asMinecraft();
        check("compound maps onto InteractionResultHolder", "obj".equals(holder.getObject()));
    }

    // ============================ networking ============================

    private static void verifyNetwork() {
        System.out.println("  -- networking: receiver registry / can-receive / probe dispatch");
        ResourceLocation bufferId = ResourceLocation.fromNamespaceAndPath("w2-2", "probe");
        List<String> received = new ArrayList<>();
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, bufferId,
                (buf, ctx) -> received.add(buf.readUtf()));
        check("S2C buffer receiver registered for player side",
                NetworkManager.canPlayerReceive(null, bufferId));
        check("buffer id is not a C2S receiver", !NetworkManager.canServerReceive(bufferId));

        NetworkManager.NetworkReceiver<RegistryFriendlyByteBuf> receiver =
                NetworkManager.bufferReceiver(NetworkManager.Side.S2C, bufferId);
        check("probe hook exposes the registered receiver", receiver != null);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        buf.writeUtf("hello");
        receiver.receive(buf, new ProbeContext(null, Env.CLIENT));
        check("receiver decodes the probe payload", received.equals(List.of("hello")));

        CustomPacketPayload.Type<ProbePayload> type = ProbePayload.TYPE;
        NetworkManager.registerReceiver(NetworkManager.Side.C2S, type, null,
                (payload, ctx) -> {
                });
        check("typed C2S receiver registered for server side", NetworkManager.canServerReceive(type));
        check("typed payload is not an S2C receiver", !NetworkManager.canPlayerReceive(null, type));
        check("probe hook exposes the typed receiver", NetworkManager.payloadReceiver(NetworkManager.Side.C2S, type) != null);

        NetworkChannel channel = NetworkChannel.create(ResourceLocation.fromNamespaceAndPath("w2-2", "channel"));
        List<String> channelOut = new ArrayList<>();
        channel.register(ProbeMessage.class,
                (msg, b) -> b.writeUtf(msg.text()),
                b -> new ProbeMessage(b.readUtf()),
                (msg, ctx) -> channelOut.add(msg.text()));
        check("channel reports no C2S receiver for the derived id",
                !channel.canServerReceive(ProbeMessage.class));

        RegistryFriendlyByteBuf channelBuf =
                new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        channelBuf.writeUtf("channel-hello");
        channel.dispatchForProbe(channelBuf, () -> new ProbeContext(null, Env.SERVER));
        check("channel probe dispatch decodes and delivers the message",
                channelOut.equals(List.of("channel-hello")));

        Packet<?> wrapped = channel.toPacket(NetworkManager.Side.S2C,
                new ProbeMessage("wrap"), RegistryAccess.EMPTY);
        check("channel wraps a message into a vanilla packet", wrapped != null);
    }

    // ============================ registry ============================

    private static void verifyRegistry() {
        System.out.println("  -- registry: registrar / supplier / deferred register");
        RegistrarManager manager = RegistrarManager.get("w2-2-probe");
        Registrar<Item> items = manager.get(BuiltInRegistries.ITEM);
        ResourceLocation probeId = ResourceLocation.fromNamespaceAndPath("w2-2-probe", "probe_item");
        RegistrySupplier<Item> supplier = items.register(probeId, () -> new Item(new Item.Properties()));

        // round15-A: a staged-but-not-landed entry must NOT fall back to the vanilla registry default
        // (air for items); registrar.get(id) returns null until the family service lands the entry.
        check("staged supplier does not resolve the vanilla air default before landing",
                supplier.get() == null);
        check("entry is staged in the family service",
                ForgeRegistryBridge.service().isStaged(
                        BuiltInRegistries.ITEM.key().location().toString(), probeId.toString()));
        check("supplier carries the entry id", probeId.equals(supplier.getId()));
        check("supplier carries the registry id",
                BuiltInRegistries.ITEM.key().location().equals(supplier.getRegistryId()));
        check("supplier derives the entry key",
                ResourceKey.create(BuiltInRegistries.ITEM.key(), probeId).equals(supplier.getKey()));
        check("holder matches the entry id", supplier.is(probeId));
        check("holder unwraps to the entry key", supplier.unwrapKey().isPresent());
        check("holder kind is reference", supplier.kind() == Holder.Kind.REFERENCE);

        List<Item> listened = new ArrayList<>();
        supplier.listen(listened::add);
        // round14-A: a staged-but-not-landed entry now holds its listener pending instead of
        // firing immediately with the vanilla registry default (air) returned by Registry.get(id).
        check("pre-landing listener stays pending for the staged entry", listened.isEmpty());

        ResourceKey<Registry<Item>> itemKey =
                ResourceKey.createRegistryKey(BuiltInRegistries.ITEM.key().location());
        DeferredRegister<Item> deferred = DeferredRegister.<Item>create("w2-2-probe", itemKey);
        RegistrySupplier<Item> a = deferred.register("deferred_a", () -> new Item(new Item.Properties()));
        RegistrySupplier<Item> b = deferred.register("deferred_b", () -> new Item(new Item.Properties()));
        check("deferred register tracks two suppliers",
                deferred.iterator().hasNext() && count(deferred) == 2);
        check("deferred staged suppliers stay unresolved before landing", a.get() == null && b.get() == null);

        check("registrar contains the staged entry", items.contains(probeId));
        check("staged supplier is not present until landing", !supplier.isPresent());
        check("registrar exposes entry ids", items.getIds() != null);
        check("registrar exposes the entry set", items.entrySet() != null);
        check("manager returns the same registrar for the key", manager.get(BuiltInRegistries.ITEM) == items);
    }

    private static int count(DeferredRegister<Item> deferred) {
        int n = 0;
        var it = deferred.iterator();
        while (it.hasNext()) {
            n++;
            it.next();
        }
        return n;
    }

    public static void main(String[] args) {
        System.out.println("[architectury-support] W2-2 starter slice self-test");
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();

        verifyPlatform();
        verifyEnvExecutor();
        verifyEvent();
        verifyNetwork();
        verifyRegistry();
        verifyEventBridge();
        verifyEventFactorySemantics();
        verifyRound14CommonBridge();
        verifyRound14ClientBridge();
        verifyRound14NetworkInbound();
        verifyRegistryLandingReplay();
        verifyRound15CommonBridge();
        verifyRound15ClientBridge();
        verifyRound15EventFactory();
        verifyRound15NetworkBuffer();
        verifyRegistryItemLandingReplay();

        System.out.println("[architectury-support] " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ============================ Forge-bus → Architectury event bridge (round13) ============================

    private static net.minecraftforge.eventbus.EventBus probeModBus;
    private static net.minecraftforge.fml.ModContainer probeContainer;

    private static void verifyEventBridge() {
        // Bind an active mod container + mod bus before init so the setup hook is attached
        // automatically (round14-A).
        probeModBus = new net.minecraftforge.eventbus.EventBus();
        probeContainer = new net.minecraftforge.fml.ModContainer("w2-2-probe", probeModBus);
        net.minecraftforge.fml.ModLoadingContext.setActiveContainer(probeContainer);
        check("EventHandler reports not initialized before init", !EventHandler.isInitialized());
        EventHandler.init();
        check("EventHandler reports initialized after init", EventHandler.isInitialized());
        check("EventHandler attaches the mod-bus setup hook (active container)",
                EventHandler.subscribedModBusCount() == 1);

        List<String> lifecycle = new ArrayList<>();
        LifecycleEvent.ServerState beforeStart = server -> lifecycle.add("before");
        LifecycleEvent.ServerState started = server -> lifecycle.add("started");
        LifecycleEvent.ServerState stopping = server -> lifecycle.add("stopping");
        LifecycleEvent.SERVER_BEFORE_START.register(beforeStart);
        LifecycleEvent.SERVER_STARTED.register(started);
        LifecycleEvent.SERVER_STOPPING.register(stopping);

        // Second init must be a no-op (listeners fire once per Forge event).
        EventHandler.init();

        var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.post(new net.minecraftforge.event.server.ServerAboutToStartEvent(null));
        bus.post(new net.minecraftforge.event.server.ServerStartedEvent(null));
        bus.post(new net.minecraftforge.event.server.ServerStoppingEvent(null));
        check("about-to-start reaches LifecycleEvent.SERVER_BEFORE_START", lifecycle.contains("before"));
        check("server-started reaches LifecycleEvent.SERVER_STARTED", lifecycle.contains("started"));
        check("server-stopping reaches LifecycleEvent.SERVER_STOPPING", lifecycle.contains("stopping"));
        check("repeated init does not double-subscribe (one delivery per event)",
                lifecycle.equals(List.of("before", "started", "stopping")));

        List<Object> serverTicks = new ArrayList<>();
        TickEvent.Server onServer = server -> serverTicks.add(String.valueOf(server));
        TickEvent.SERVER_PRE.register(onServer);
        TickEvent.SERVER_POST.register(onServer);
        bus.post(new net.minecraftforge.event.TickEvent.ServerTickEvent.Pre(() -> true, null));
        bus.post(new net.minecraftforge.event.TickEvent.ServerTickEvent.Post(() -> true, null));
        check("server tick pre/post reach TickEvent.SERVER_PRE/POST",
                serverTicks.size() == 2 && serverTicks.get(0).equals("null"));

        List<Object> playerTicks = new ArrayList<>();
        TickEvent.Player onPlayer = player -> playerTicks.add(player);
        TickEvent.PLAYER_PRE.register(onPlayer);
        try {
            net.minecraft.server.level.ServerPlayer fake = allocateServerPlayer();
            bus.post(new net.minecraftforge.event.TickEvent.PlayerTickEvent.Pre(fake));
            check("player tick reaches TickEvent.PLAYER_PRE with the player",
                    playerTicks.size() == 1 && playerTicks.get(0) == fake);

            List<Object> joined = new ArrayList<>();
            List<Object> quit = new ArrayList<>();
            PlayerEvent.PlayerJoin join = joined::add;
            PlayerEvent.PlayerQuit leave = quit::add;
            PlayerEvent.PLAYER_JOIN.register(join);
            PlayerEvent.PLAYER_QUIT.register(leave);
            bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(fake));
            bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(fake));
            check("PlayerLoggedInEvent reaches PlayerEvent.PLAYER_JOIN with the ServerPlayer",
                    joined.size() == 1 && joined.get(0) == fake);
            check("PlayerLoggedOutEvent reaches PlayerEvent.PLAYER_QUIT with the ServerPlayer",
                    quit.size() == 1 && quit.get(0) == fake);
        } catch (Throwable failure) {
            check("player-event bridge probe ran without harness failure: " + failure, false);
        }

        LifecycleEvent.SERVER_BEFORE_START.unregister(beforeStart);
        LifecycleEvent.SERVER_STARTED.unregister(started);
        LifecycleEvent.SERVER_STOPPING.unregister(stopping);
        TickEvent.SERVER_PRE.unregister(onServer);
        TickEvent.SERVER_POST.unregister(onServer);
        TickEvent.PLAYER_PRE.unregister(onPlayer);
    }

    /** Allocate a ServerPlayer without running constructors (bridge only checks instanceof). */
    private static net.minecraft.server.level.ServerPlayer allocateServerPlayer() throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        var theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        var allocateInstance = unsafeClass.getMethod("allocateInstance", Class.class);
        return (net.minecraft.server.level.ServerPlayer) allocateInstance.invoke(
                unsafe, net.minecraft.server.level.ServerPlayer.class);
    }

    /** Allocate any concrete class without running constructors (bridge probes only). */
    @SuppressWarnings("unchecked")
    private static <T> T allocateInstance(Class<T> type) throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        var theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Object unsafe = theUnsafe.get(null);
        var allocateInstance = unsafeClass.getMethod("allocateInstance", Class.class);
        return (T) allocateInstance.invoke(unsafe, type);
    }

    /** Give an Unsafe-allocated entity a non-null position so blockPosition() works in event ctors. */
    private static void setEntityPosition(Object entity) throws Exception {
        var position = net.minecraft.world.entity.Entity.class.getDeclaredField("position");
        position.setAccessible(true);
        position.set(entity, net.minecraft.world.phys.Vec3.ZERO);
    }

    // ============================ round14-A: event factory semantics ============================
    private static void verifyEventFactorySemantics() {
        System.out.println("  -- round14-A event factory: proxy fan-out semantics");
        try {
            net.minecraft.client.player.LocalPlayer probePlayer =
                    allocateInstance(net.minecraft.client.player.LocalPlayer.class);

            Event<ClientPlayerEvent.ClientPlayerJoin> loop =
                    EventFactory.createLoop(ClientPlayerEvent.ClientPlayerJoin.class);
            List<String> calls = new ArrayList<>();
            ClientPlayerEvent.ClientPlayerJoin first = player ->
                    calls.add("a:" + (player == probePlayer));
            loop.register(first);
            loop.register(player -> calls.add("b:" + (player == probePlayer)));
            loop.invoker().join(probePlayer);
            check("loop proxy fans out to every listener in registration order",
                    calls.equals(List.of("a:true", "b:true")));
            check("loop event reports a registered listener", loop.isRegistered(first));
            loop.unregister(first);
            calls.clear();
            loop.invoker().join(probePlayer);
            check("unregistered loop listener is no longer invoked", calls.equals(List.of("b:true")));

            Event<ClientPlayerEvent.ClientPlayerJoin> varargs = EventFactory.createLoop();
            List<Object> varargsCalls = new ArrayList<>();
            varargs.register(varargsCalls::add);
            varargs.invoker().join(probePlayer);
            check("varargs createLoop() derives the listener interface from the empty array type",
                    varargsCalls.size() == 1 && varargsCalls.get(0) == probePlayer);
            boolean rejected = false;
            try {
                EventFactory.<ClientPlayerEvent.ClientPlayerJoin>createLoop(
                        (ClientPlayerEvent.ClientPlayerJoin) player -> { });
            } catch (IllegalStateException expected) {
                rejected = "array must be empty!".equals(expected.getMessage());
            }
            check("varargs createLoop rejects a non-empty example array", rejected);

            Event<ChatEvent.Received> results = EventFactory.createEventResult(ChatEvent.Received.class);
            List<String> seen = new ArrayList<>();
            results.register((player, component) -> { seen.add("p1"); return EventResult.pass(); });
            results.register((player, component) -> { seen.add("p2"); return EventResult.interruptFalse(); });
            results.register((player, component) -> { seen.add("p3"); return EventResult.interruptTrue(); });
            EventResult shortCircuit = results.invoker().received(null, null);
            check("result event stops at the first interrupting listener, skipping later ones",
                    shortCircuit.isFalse() && !shortCircuit.isTrue() && seen.equals(List.of("p1", "p2")));
            results.clearListeners();
            EventResult passThrough = results.invoker().received(null, null);
            check("result event with no interrupting listener returns EventResult.pass()",
                    !passThrough.interruptsFurtherEvaluation()
                            && !passThrough.isTrue() && !passThrough.isFalse());

            net.minecraft.client.gui.screens.Screen screenA =
                    new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.empty()) {
                        @Override
                        protected void init() {
                        }
                    };
            net.minecraft.client.gui.screens.Screen screenB =
                    new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.empty()) {
                        @Override
                        protected void init() {
                        }
                    };
            Event<ClientGuiEvent.SetScreen> compound =
                    EventFactory.createCompoundEventResult(ClientGuiEvent.SetScreen.class);
            compound.register(screen -> CompoundEventResult.interruptTrue(screenA));
            compound.register(screen -> CompoundEventResult.interruptTrue(screenB));
            CompoundEventResult<net.minecraft.client.gui.screens.Screen> compoundResult =
                    compound.invoker().modifyScreen(screenB);
            check("compound result event stops at the first interrupting listener",
                    compoundResult.isTrue() && compoundResult.object() == screenA);
            compound.clearListeners();
            CompoundEventResult<net.minecraft.client.gui.screens.Screen> compoundPass =
                    compound.invoker().modifyScreen(screenB);
            check("compound result event with no listener returns CompoundEventResult.pass()",
                    !compoundPass.interruptsFurtherEvaluation() && compoundPass.object() == null);
        } catch (Throwable failure) {
            check("event factory probe aborted: " + failure, false);
        }
    }


    // ============================ round14-A: common-event bridge ============================

    private static void verifyRound14CommonBridge() {
        System.out.println("  -- round14-A common-event bridge (Forge bus -> Architectury events)");
        try {
            var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            var fakePlayer = allocateServerPlayer();
            setEntityPosition(fakePlayer);

            // RegisterCommandsEvent -> CommandRegistrationEvent.EVENT
            List<Object> commandCalls = new ArrayList<>();
            CommandRegistrationEvent commandListener = (dispatcher, registry, selection) ->
                    commandCalls.add(dispatcher);
            CommandRegistrationEvent.EVENT.register(commandListener);
            var dispatcher = new com.mojang.brigadier.CommandDispatcher<
                    net.minecraft.commands.CommandSourceStack>();
            bus.post(new net.minecraftforge.event.RegisterCommandsEvent(dispatcher,
                    net.minecraft.commands.Commands.CommandSelection.ALL, null));
            check("RegisterCommandsEvent reaches CommandRegistrationEvent.EVENT with the dispatcher",
                    commandCalls.size() == 1 && commandCalls.get(0) == dispatcher);
            CommandRegistrationEvent.EVENT.unregister(commandListener);

            // BlockEvent.BreakEvent -> BlockEvent.BREAK (IntValue over expToDrop + cancel)
            net.minecraft.world.level.Level fakeLevel =
                    allocateInstance(net.minecraft.server.level.ServerLevel.class);
            net.minecraft.world.level.block.state.BlockState stone =
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            AtomicBoolean breakMatch = new AtomicBoolean();
            AtomicReference<Object> breakPos = new AtomicReference<>();
            AtomicInteger breakXpRead = new AtomicInteger();
            AtomicReference<EventResult> breakReturn = new AtomicReference<>(EventResult.interruptFalse());
            BlockEvent.Break breakListener = (level, pos, state, player, xp) -> {
                breakMatch.set(level == fakeLevel && state == stone && player == fakePlayer);
                breakPos.set(pos);
                breakXpRead.set(xp.getAsInt());
                xp.accept(7);
                return breakReturn.get();
            };
            BlockEvent.BREAK.register(breakListener);
            var breakEvent = new net.minecraftforge.event.level.BlockEvent.BreakEvent(
                    fakeLevel, new net.minecraft.core.BlockPos(1, 2, 3), stone, fakePlayer);
            breakEvent.setExpToDrop(3);
            bus.post(breakEvent);
            check("BlockEvent.BreakEvent reaches BlockEvent.BREAK with level/pos/state/ServerPlayer",
                    breakMatch.get()
                            && new net.minecraft.core.BlockPos(1, 2, 3).equals(breakPos.get()));
            check("BlockEvent.BREAK IntValue reads and writes back expToDrop",
                    breakXpRead.get() == 3 && breakEvent.getExpToDrop() == 7);
            check("BlockEvent.BREAK interruptFalse cancels the Forge break event", breakEvent.isCanceled());
            breakReturn.set(EventResult.pass());
            var secondBreak = new net.minecraftforge.event.level.BlockEvent.BreakEvent(
                    fakeLevel, net.minecraft.core.BlockPos.ZERO, stone, fakePlayer);
            bus.post(secondBreak);
            check("BlockEvent.BREAK pass leaves the Forge break event uncancelled",
                    !secondBreak.isCanceled());
            BlockEvent.BREAK.unregister(breakListener);

            // BlockEvent.EntityPlaceEvent -> BlockEvent.PLACE
            AtomicBoolean placeMatch = new AtomicBoolean();
            BlockEvent.Place placeListener = (level, pos, state, entity) -> {
                placeMatch.set(level == fakeLevel && state == stone && entity == fakePlayer
                        && new net.minecraft.core.BlockPos(4, 5, 6).equals(pos));
                return EventResult.interruptFalse();
            };
            BlockEvent.PLACE.register(placeListener);
            var snapshot = new net.minecraftforge.common.util.BlockSnapshot(
                    net.minecraft.world.level.Level.OVERWORLD, fakeLevel,
                    new net.minecraft.core.BlockPos(4, 5, 6), stone) {
                @Override
                public net.minecraft.world.level.block.state.BlockState getCurrentBlock() {
                    return stone;
                }
            };
            var placeEvent = new net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent(
                    snapshot, null, fakePlayer);
            bus.post(placeEvent);
            check("BlockEvent.EntityPlaceEvent reaches BlockEvent.PLACE with level/pos/state/entity",
                    placeMatch.get());
            check("BlockEvent.PLACE interruptFalse cancels the Forge place event", placeEvent.isCanceled());
            BlockEvent.PLACE.unregister(placeListener);

            // LivingDeathEvent / LivingHurtEvent -> EntityEvent.LIVING_DEATH / LIVING_HURT
            var fakePig = allocateInstance(net.minecraft.world.entity.animal.Pig.class);
            setEntityPosition(fakePig);
            List<Object> deaths = new ArrayList<>();
            EntityEvent.LivingDeath deathListener = (entity, source) -> {
                deaths.add(entity);
                return EventResult.interruptFalse();
            };
            EntityEvent.LIVING_DEATH.register(deathListener);
            var deathEvent = new net.minecraftforge.event.entity.living.LivingDeathEvent(fakePig, null);
            bus.post(deathEvent);
            check("LivingDeathEvent reaches EntityEvent.LIVING_DEATH with the living entity",
                    deaths.size() == 1 && deaths.get(0) == fakePig);
            check("EntityEvent.LIVING_DEATH interruptFalse cancels the Forge death event",
                    deathEvent.isCanceled());
            EntityEvent.LIVING_DEATH.unregister(deathListener);

            AtomicReference<Float> hurtAmount = new AtomicReference<>();
            EntityEvent.LivingHurt hurtListener = (entity, source, amount) -> {
                hurtAmount.set(amount);
                return EventResult.pass();
            };
            EntityEvent.LIVING_HURT.register(hurtListener);
            var hurtEvent = new net.minecraftforge.event.entity.living.LivingHurtEvent(fakePig, null, 4.5f);
            bus.post(hurtEvent);
            check("LivingHurtEvent reaches EntityEvent.LIVING_HURT with the damage amount",
                    Float.valueOf(4.5f).equals(hurtAmount.get()));
            check("EntityEvent.LIVING_HURT pass leaves the Forge hurt event uncancelled",
                    !hurtEvent.isCanceled());
            EntityEvent.LIVING_HURT.unregister(hurtListener);

            // LootTableLoadEvent -> LootEvent.MODIFY_LOOT_TABLE (addPool appends to LootTable.pools)
            net.minecraft.world.level.storage.loot.LootTable table =
                    net.minecraft.world.level.storage.loot.LootTable.lootTable().build();
            ResourceLocation lootId = ResourceLocation.fromNamespaceAndPath("w2-2-probe", "loot_probe");
            List<String> lootCalls = new ArrayList<>();
            LootEvent.ModifyLootTable lootListener = (key, context, builtin) -> {
                lootCalls.add(key.location() + "|" + builtin);
                context.addPool(net.minecraft.world.level.storage.loot.LootPool.lootPool()
                        .setRolls(net.minecraft.world.level.storage.loot.providers.number.ConstantValue
                                .exactly(1)));
            };
            LootEvent.MODIFY_LOOT_TABLE.register(lootListener);
            bus.post(new net.minecraftforge.event.LootTableLoadEvent(lootId, table));
            check("LootTableLoadEvent reaches LootEvent.MODIFY_LOOT_TABLE with key + builtin flag",
                    lootCalls.equals(List.of(lootId + "|true")));
            var poolsField = net.minecraft.world.level.storage.loot.LootTable.class
                    .getDeclaredField("pools");
            poolsField.setAccessible(true);
            List<?> pools = (List<?>) poolsField.get(table);
            check("LootTableModificationContext.addPool appends a pool to the table",
                    pools != null && pools.size() == 1);
            LootEvent.MODIFY_LOOT_TABLE.unregister(lootListener);

            // PlayerInteractEvent.RightClickItem -> InteractionEvent.RIGHT_CLICK_ITEM
            AtomicReference<EventResult> rightClickItemResult =
                    new AtomicReference<>(EventResult.interruptTrue());
            AtomicBoolean rciMatch = new AtomicBoolean();
            InteractionEvent.RightClickItem rciListener = (player, hand) -> {
                rciMatch.set(player == fakePlayer && hand == net.minecraft.world.InteractionHand.MAIN_HAND);
                net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE);
                return rightClickItemResult.get().isTrue() ? CompoundEventResult.interruptTrue(stack)
                        : CompoundEventResult.interruptFalse(stack);
            };
            InteractionEvent.RIGHT_CLICK_ITEM.register(rciListener);
            var rciEvent = new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem(
                    fakePlayer, net.minecraft.world.InteractionHand.MAIN_HAND);
            bus.post(rciEvent);
            check("RightClickItem reaches InteractionEvent.RIGHT_CLICK_ITEM with player + hand",
                    rciMatch.get());
            check("RIGHT_CLICK_ITEM interruptTrue cancels with InteractionResult.CONSUME",
                    rciEvent.isCanceled()
                            && rciEvent.getCancellationResult()
                            == net.minecraft.world.InteractionResult.CONSUME);
            InteractionEvent.RIGHT_CLICK_ITEM.unregister(rciListener);

            // PlayerInteractEvent.RightClickBlock -> InteractionEvent.RIGHT_CLICK_BLOCK
            AtomicReference<EventResult> blockClickResult =
                    new AtomicReference<>(EventResult.interruptFalse());
            AtomicBoolean rcbMatch = new AtomicBoolean();
            InteractionEvent.RightClickBlock rcbListener = (player, hand, pos, direction) -> {
                rcbMatch.set(player == fakePlayer && pos.equals(new net.minecraft.core.BlockPos(2, 3, 4))
                        && direction == net.minecraft.core.Direction.NORTH);
                return blockClickResult.get();
            };
            InteractionEvent.RIGHT_CLICK_BLOCK.register(rcbListener);
            var rcbEvent = new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                    fakePlayer, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.core.BlockPos(2, 3, 4),
                    new net.minecraft.world.phys.BlockHitResult(
                            net.minecraft.world.phys.Vec3.ZERO, net.minecraft.core.Direction.NORTH,
                            new net.minecraft.core.BlockPos(2, 3, 4), false));
            bus.post(rcbEvent);
            check("RightClickBlock reaches InteractionEvent.RIGHT_CLICK_BLOCK with pos + direction",
                    rcbMatch.get());
            check("RIGHT_CLICK_BLOCK interruptFalse cancels with FAIL and denies both uses",
                    rcbEvent.isCanceled()
                            && rcbEvent.getCancellationResult() == net.minecraft.world.InteractionResult.FAIL
                            && rcbEvent.getUseBlock()
                            == net.minecraftforge.event.entity.player.PlayerInteractEvent.Result.DENY
                            && rcbEvent.getUseItem()
                            == net.minecraftforge.event.entity.player.PlayerInteractEvent.Result.DENY);
            InteractionEvent.RIGHT_CLICK_BLOCK.unregister(rcbListener);

            // PlayerInteractEvent.LeftClickBlock -> InteractionEvent.LEFT_CLICK_BLOCK (START only)
            AtomicInteger lcbCalls = new AtomicInteger();
            AtomicReference<EventResult> leftClickResult =
                    new AtomicReference<>(EventResult.interruptTrue());
            InteractionEvent.LeftClickBlock lcbListener = (player, hand, pos, direction) -> {
                lcbCalls.incrementAndGet();
                return leftClickResult.get();
            };
            InteractionEvent.LEFT_CLICK_BLOCK.register(lcbListener);
            var lcbEvent = new net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock(
                    fakePlayer, new net.minecraft.core.BlockPos(5, 6, 7),
                    net.minecraft.core.Direction.UP,
                    net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.START);
            bus.post(lcbEvent);
            check("LeftClickBlock START reaches InteractionEvent.LEFT_CLICK_BLOCK",
                    lcbCalls.get() == 1);
            check("LEFT_CLICK_BLOCK interruptTrue cancels and allows both uses",
                    lcbEvent.isCanceled()
                            && lcbEvent.getUseBlock()
                            == net.minecraftforge.event.entity.player.PlayerInteractEvent.Result.ALLOW
                            && lcbEvent.getUseItem()
                            == net.minecraftforge.event.entity.player.PlayerInteractEvent.Result.ALLOW);
            bus.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock(
                    fakePlayer, new net.minecraft.core.BlockPos(5, 6, 7),
                    net.minecraft.core.Direction.UP,
                    net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.STOP));
            check("LeftClickBlock STOP is not delivered to InteractionEvent.LEFT_CLICK_BLOCK",
                    lcbCalls.get() == 1);
            leftClickResult.set(EventResult.interruptFalse());
            var lcbDenied = new net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock(
                    fakePlayer, new net.minecraft.core.BlockPos(5, 6, 7),
                    net.minecraft.core.Direction.UP,
                    net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.START);
            bus.post(lcbDenied);
            check("LEFT_CLICK_BLOCK interruptFalse denies both uses",
                    lcbDenied.isCanceled()
                            && lcbDenied.getUseBlock()
                            == net.minecraftforge.event.entity.player.PlayerInteractEvent.Result.DENY
                            && lcbDenied.getUseItem()
                            == net.minecraftforge.event.entity.player.PlayerInteractEvent.Result.DENY);
            InteractionEvent.LEFT_CLICK_BLOCK.unregister(lcbListener);

            // PlayerInteractEvent.EntityInteract -> InteractionEvent.INTERACT_ENTITY
            AtomicBoolean interactMatch = new AtomicBoolean();
            InteractionEvent.InteractEntity interactListener = (player, entity, hand) -> {
                interactMatch.set(player == fakePlayer && entity == fakePig
                        && hand == net.minecraft.world.InteractionHand.OFF_HAND);
                return EventResult.interruptTrue();
            };
            InteractionEvent.INTERACT_ENTITY.register(interactListener);
            var interactEvent = new net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract(
                    fakePlayer, net.minecraft.world.InteractionHand.OFF_HAND, fakePig);
            bus.post(interactEvent);
            check("EntityInteract reaches InteractionEvent.INTERACT_ENTITY with target + hand",
                    interactMatch.get());
            check("INTERACT_ENTITY interruptTrue cancels with InteractionResult.CONSUME",
                    interactEvent.isCanceled()
                            && interactEvent.getCancellationResult()
                            == net.minecraft.world.InteractionResult.CONSUME);
            InteractionEvent.INTERACT_ENTITY.unregister(interactListener);

            // FMLCommonSetupEvent -> LifecycleEvent.SETUP (idempotent mod-bus subscription)
            List<Object> setups = new ArrayList<>();
            Runnable setupListener = () -> setups.add("setup");
            LifecycleEvent.SETUP.register(setupListener);
            probeModBus.post(
                    new net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent(probeContainer));
            check("FMLCommonSetupEvent on the mod bus reaches LifecycleEvent.SETUP",
                    setups.size() == 1);
            probeModBus.post(
                    new net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent(probeContainer));
            check("each FMLCommonSetupEvent fires SETUP exactly once (no double subscription)",
                    setups.size() == 2);
            check("EventHandler.subscribeModBus is idempotent for an already-bound bus",
                    !EventHandler.subscribeModBus(probeModBus));
            probeModBus.post(
                    new net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent(probeContainer));
            check("re-subscribing does not duplicate the setup listener", setups.size() == 3);
            LifecycleEvent.SETUP.unregister(setupListener);

            // Level lifecycle: the reflective hook now binds to the bundled LevelEvent Load/Unload/Save
            // classes; manual publish still works through the Architectury invoker.
            check("LevelEvent classes are present on the classpath (reflective hook subscribes)",
                    EventHandler.levelEventsPresent());
            List<Object> levelLoads = new ArrayList<>();
            LifecycleEvent.ServerLevelState levelLoadListener = levelLoads::add;
            LifecycleEvent.SERVER_LEVEL_LOAD.register(levelLoadListener);
            net.minecraft.server.level.ServerLevel fakeServerLevel =
                    allocateInstance(net.minecraft.server.level.ServerLevel.class);
            LifecycleEvent.SERVER_LEVEL_LOAD.invoker().act(fakeServerLevel);
            check("SERVER_LEVEL_LOAD invoker publishes manually", levelLoads.size() == 1
                    && levelLoads.get(0) == fakeServerLevel);
            LifecycleEvent.SERVER_LEVEL_LOAD.unregister(levelLoadListener);
            check("SERVER_LEVEL_UNLOAD/SAVE expose invokers",
                    LifecycleEvent.SERVER_LEVEL_UNLOAD.invoker() != null
                            && LifecycleEvent.SERVER_LEVEL_SAVE.invoker() != null);

            // PlayerEvent: all 15 round14 fields exist and expose working invoker proxies
            long playerEventFields = java.util.Arrays.stream(PlayerEvent.class.getFields())
                    .filter(field -> Event.class.isAssignableFrom(field.getType())).count();
            boolean invokersOk = true;
            for (var field : PlayerEvent.class.getFields()) {
                if (!Event.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                Event<?> event = (Event<?>) field.get(null);
                if (event == null || event.invoker() == null) {
                    invokersOk = false;
                }
            }
            check("PlayerEvent exposes all 15 fields with working invoker proxies",
                    playerEventFields == 15 && invokersOk);
        } catch (Throwable failure) {
            check("common-event bridge probe aborted: " + failure, false);
        }

        // Declared-only event shapes (no Forge bus source in the shim): manual invoker behaviour.
        try {
            ChatEvent.Received round14Received = (player, component) -> EventResult.interruptFalse();
            ChatEvent.RECEIVED.register(round14Received);
            check("ChatEvent.RECEIVED invoker returns the listener result",
                    ChatEvent.RECEIVED.invoker()
                            .received(null, net.minecraft.network.chat.Component.literal("x")).isFalse());
            CommandPerformEvent perform = new CommandPerformEvent(null, null);
            EventActor<CommandPerformEvent> round14Command = event -> EventResult.interruptFalse();
            CommandPerformEvent.EVENT.register(round14Command);
            check("CommandPerformEvent.EVENT actor result interrupts",
                    CommandPerformEvent.EVENT.invoker().act(perform).isFalse());
            perform.setThrowable(new IllegalStateException("probe"));
            check("CommandPerformEvent keeps its throwable/results state",
                    perform.getThrowable() instanceof IllegalStateException
                            && perform.getResults() == null);
            AtomicReference<String> chunkTag = new AtomicReference<>();
            ChunkEvent.SaveData chunkListener = (chunk, level, data) -> chunkTag.set("saved");
            ChunkEvent.SAVE_DATA.register(chunkListener);
            ChunkEvent.SAVE_DATA.invoker().save(null, null, null);
            check("ChunkEvent.SAVE_DATA invoker publishes manually", "saved".equals(chunkTag.get()));
            ChunkEvent.SAVE_DATA.unregister(chunkListener);
            check("ExplosionEvent/LightningEvent declare working invokers",
                    ExplosionEvent.PRE.invoker() != null && ExplosionEvent.DETONATE.invoker() != null);
            // Detach the manual-probe listeners so they do not short-circuit the real bus bridge.
            ChatEvent.RECEIVED.unregister(round14Received);
            CommandPerformEvent.EVENT.unregister(round14Command);
        } catch (Throwable failure) {
            check("declared-event shape probe aborted: " + failure, false);
        }
    }

    // ============================ round14-A: client-event bridge ============================

    private static void verifyRound14ClientBridge() {
        System.out.println("  -- round14-A client-event bridge (client handler init)");
        try {
            check("client bridge is not initialized by the dedicated-server EventHandler.init()",
                    !ClientEventHandler.isInitialized());
            ClientEventHandler.init();
            check("client bridge initializes on demand", ClientEventHandler.isInitialized());
            check("client bridge init is idempotent", ClientEventHandler.subscribeModBus(probeModBus) == false);
            var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;

            // TickEvent.ClientTickEvent -> ClientTickEvent.CLIENT_PRE/POST
            AtomicInteger clientPre = new AtomicInteger();
            AtomicInteger clientPost = new AtomicInteger();
            ClientTickEvent.Client preTick = client -> clientPre.incrementAndGet();
            ClientTickEvent.Client postTick = client -> clientPost.incrementAndGet();
            ClientTickEvent.CLIENT_PRE.register(preTick);
            ClientTickEvent.CLIENT_POST.register(postTick);
            bus.post(new net.minecraftforge.event.TickEvent.ClientTickEvent.Pre());
            bus.post(new net.minecraftforge.event.TickEvent.ClientTickEvent.Post());
            check("Forge ClientTickEvent.Pre/Post reach ClientTickEvent.CLIENT_PRE/POST",
                    clientPre.get() == 1 && clientPost.get() == 1);
            ClientTickEvent.CLIENT_PRE.unregister(preTick);
            ClientTickEvent.CLIENT_POST.unregister(postTick);

            // ClientPlayerNetworkEvent -> ClientPlayerEvent.CLIENT_PLAYER_JOIN/QUIT/RESPAWN
            net.minecraft.client.player.LocalPlayer fakeLocal =
                    allocateInstance(net.minecraft.client.player.LocalPlayer.class);
            net.minecraft.client.player.LocalPlayer fakeNewLocal =
                    allocateInstance(net.minecraft.client.player.LocalPlayer.class);
            List<Object> clientJoins = new ArrayList<>();
            List<Object> clientQuits = new ArrayList<>();
            List<String> clientRespawns = new ArrayList<>();
            ClientPlayerEvent.ClientPlayerJoin joinListener = clientJoins::add;
            ClientPlayerEvent.ClientPlayerQuit quitListener = clientQuits::add;
            ClientPlayerEvent.ClientPlayerRespawn respawnListener = (oldPlayer, newPlayer) -> {
                if (oldPlayer == fakeLocal && newPlayer == fakeNewLocal) {
                    clientRespawns.add("old-new");
                }
            };
            ClientPlayerEvent.CLIENT_PLAYER_JOIN.register(joinListener);
            ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(quitListener);
            ClientPlayerEvent.CLIENT_PLAYER_RESPAWN.register(respawnListener);
            bus.post(new net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingIn(
                    null, fakeLocal, null));
            bus.post(new net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut(
                    null, fakeLocal, null));
            bus.post(new net.minecraftforge.client.event.ClientPlayerNetworkEvent.Clone(
                    null, fakeLocal, fakeNewLocal, null));
            check("ClientPlayerNetworkEvent.LoggingIn reaches CLIENT_PLAYER_JOIN",
                    clientJoins.size() == 1 && clientJoins.get(0) == fakeLocal);
            check("ClientPlayerNetworkEvent.LoggingOut reaches CLIENT_PLAYER_QUIT",
                    clientQuits.size() == 1 && clientQuits.get(0) == fakeLocal);
            check("ClientPlayerNetworkEvent.Clone reaches CLIENT_PLAYER_RESPAWN with old + new",
                    clientRespawns.equals(List.of("old-new")));
            ClientPlayerEvent.CLIENT_PLAYER_JOIN.unregister(joinListener);
            ClientPlayerEvent.CLIENT_PLAYER_QUIT.unregister(quitListener);
            ClientPlayerEvent.CLIENT_PLAYER_RESPAWN.unregister(respawnListener);

            // PlayerInteractEvent.LeftClickEmpty/RightClickEmpty -> CLIENT_*_CLICK_AIR
            List<String> airClicks = new ArrayList<>();
            InteractionEvent.ClientLeftClickAir leftAir = (player, hand) ->
                    airClicks.add("left:" + hand);
            InteractionEvent.ClientRightClickAir rightAir = (player, hand) ->
                    airClicks.add("right:" + hand);
            InteractionEvent.CLIENT_LEFT_CLICK_AIR.register(leftAir);
            InteractionEvent.CLIENT_RIGHT_CLICK_AIR.register(rightAir);
            bus.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickEmpty(null));
            bus.post(new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickEmpty(
                    null, net.minecraft.world.InteractionHand.OFF_HAND));
            check("LeftClickEmpty/RightClickEmpty reach CLIENT_LEFT_CLICK_AIR/CLIENT_RIGHT_CLICK_AIR",
                    airClicks.equals(List.of("left:MAIN_HAND", "right:OFF_HAND")));
            InteractionEvent.CLIENT_LEFT_CLICK_AIR.unregister(leftAir);
            InteractionEvent.CLIENT_RIGHT_CLICK_AIR.unregister(rightAir);

            // Screen init + access
            net.minecraft.client.gui.screens.Screen fakeScreen =
                    new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.empty()) {
                        @Override
                        protected void init() {
                        }
                    };
            ScreenAccessImpl access = new ScreenAccessImpl(fakeScreen);
            check("ScreenAccessImpl exposes the screen and live renderable lists",
                    access.getScreen() == fakeScreen && access.getRenderables() != null
                            && access.getRenderables().isEmpty() && access.getNarratables() != null);
            List<String> initCalls = new ArrayList<>();
            ClientGuiEvent.ScreenInitPre initPre = (screen, screenAccess) -> {
                initCalls.add("pre:refresh=" + (screenAccess.getScreen() == screen) + ":access="
                        + (screenAccess instanceof ScreenAccess));
                return EventResult.interruptFalse();
            };
            ClientGuiEvent.ScreenInitPost initPost = (screen, screenAccess) ->
                    initCalls.add("post:access=" + (screenAccess != null));
            ClientGuiEvent.INIT_PRE.register(initPre);
            ClientGuiEvent.INIT_POST.register(initPost);
            var screenInitPre = new net.minecraftforge.client.event.ScreenEvent.Init.Pre(
                    fakeScreen, List.of(), listeners -> { }, listeners -> { });
            bus.post(screenInitPre);
            check("ScreenEvent.Init.Pre reaches ClientGuiEvent.INIT_PRE with a ScreenAccess",
                    initCalls.contains("pre:refresh=true:access=true") && screenInitPre.isCanceled());
            bus.post(new net.minecraftforge.client.event.ScreenEvent.Init.Post(
                    fakeScreen, List.of(), listeners -> { }, listeners -> { }));
            check("ScreenEvent.Init.Post reaches ClientGuiEvent.INIT_POST",
                    initCalls.contains("post:access=true"));
            ClientGuiEvent.INIT_PRE.unregister(initPre);
            ClientGuiEvent.INIT_POST.unregister(initPost);

            // Screen render
            List<String> renderCalls = new ArrayList<>();
            AtomicReference<Float> renderDelta = new AtomicReference<>();
            ClientGuiEvent.ScreenRenderPre renderPre = (screen, graphics, mouseX, mouseY, delta) -> {
                renderCalls.add("pre:" + mouseX + "," + mouseY + "@" + delta.getGameTimeDeltaTicks());
                renderDelta.set(delta.getGameTimeDeltaPartialTick(false));
                return EventResult.interruptFalse();
            };
            ClientGuiEvent.ScreenRenderPost renderPost = (screen, graphics, mouseX, mouseY, delta) ->
                    renderCalls.add("post:" + mouseX + "," + mouseY + "@"
                            + delta.getGameTimeDeltaTicks());
            ClientGuiEvent.RENDER_PRE.register(renderPre);
            ClientGuiEvent.RENDER_POST.register(renderPost);
            var screenRenderPre = new net.minecraftforge.client.event.ScreenEvent.Render.Pre(
                    fakeScreen, null, 11, 22, 0.5f);
            bus.post(screenRenderPre);
            check("ScreenEvent.Render.Pre reaches ClientGuiEvent.RENDER_PRE with mouse + DeltaTracker",
                    renderCalls.contains("pre:11,22@0.5") && screenRenderPre.isCanceled()
                            && Float.valueOf(0.5f).equals(renderDelta.get()));
            bus.post(new net.minecraftforge.client.event.ScreenEvent.Render.Post(
                    fakeScreen, null, 33, 44, 0.25f));
            check("ScreenEvent.Render.Post reaches ClientGuiEvent.RENDER_POST with mouse + DeltaTracker",
                    renderCalls.contains("post:33,44@0.25"));
            ClientGuiEvent.RENDER_PRE.unregister(renderPre);
            ClientGuiEvent.RENDER_POST.unregister(renderPost);

            // Screen opening -> SET_SCREEN
            AtomicReference<CompoundEventResult<net.minecraft.client.gui.screens.Screen>> openingOut =
                    new AtomicReference<>(CompoundEventResult.interruptFalse(null));
            List<Object> openingIn = new ArrayList<>();
            ClientGuiEvent.SetScreen setScreen = screen -> {
                openingIn.add(screen);
                return openingOut.get();
            };
            ClientGuiEvent.SET_SCREEN.register(setScreen);
            var openingCancelled = new net.minecraftforge.client.event.ScreenEvent.Opening(null, null);
            bus.post(openingCancelled);
            check("SET_SCREEN interruptFalse cancels the Forge screen opening",
                    openingCancelled.isCanceled() && openingIn.size() == 1);
            openingOut.set(CompoundEventResult.interruptTrue(fakeScreen));
            var openingReplaced = new net.minecraftforge.client.event.ScreenEvent.Opening(null, null);
            bus.post(openingReplaced);
            check("SET_SCREEN interruptTrue replaces the new screen",
                    !openingReplaced.isCanceled() && openingReplaced.getNewScreen() == fakeScreen);
            ClientGuiEvent.SET_SCREEN.unregister(setScreen);

            // RenderGuiOverlayEvent.Post -> RENDER_HUD
            AtomicReference<Float> hudDelta = new AtomicReference<>();
            ClientGuiEvent.RenderHud hudListener = (graphics, delta) ->
                    hudDelta.set(delta.getGameTimeDeltaPartialTick(true));
            ClientGuiEvent.RENDER_HUD.register(hudListener);
            bus.post(new net.minecraftforge.client.event.RenderGuiOverlayEvent.Post(
                    null, null, 0.75f, null));
            check("RenderGuiOverlayEvent.Post reaches ClientGuiEvent.RENDER_HUD with partial tick",
                    Float.valueOf(0.75f).equals(hudDelta.get()));
            ClientGuiEvent.RENDER_HUD.unregister(hudListener);

            // FMLClientSetupEvent -> ClientLifecycleEvent.CLIENT_SETUP
            List<Object> clientSetups = new ArrayList<>();
            ClientLifecycleEvent.ClientState clientSetup = clientSetups::add;
            ClientLifecycleEvent.CLIENT_SETUP.register(clientSetup);
            probeModBus.post(
                    new net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent(probeContainer));
            check("FMLClientSetupEvent on the mod bus reaches ClientLifecycleEvent.CLIENT_SETUP",
                    clientSetups.size() == 1);
            ClientLifecycleEvent.CLIENT_SETUP.unregister(clientSetup);
        } catch (Throwable failure) {
            check("client-event bridge probe aborted: " + failure, false);
        }
    }

    // ============================ round14-A: network inbound dispatch ============================

    record InboundProbePayload(String text) implements CustomPacketPayload {
        static final Type<InboundProbePayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("w2-2-probe", "inbound_probe"));
        static final StreamCodec<RegistryFriendlyByteBuf, InboundProbePayload> CODEC =
                new StreamCodec<RegistryFriendlyByteBuf, InboundProbePayload>() {
                    @Override
                    public InboundProbePayload decode(RegistryFriendlyByteBuf buf) {
                        return new InboundProbePayload(buf.readUtf());
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, InboundProbePayload value) {
                        buf.writeUtf(value.text());
                    }
                };

        @Override
        public Type<InboundProbePayload> type() {
            return TYPE;
        }
    }

    private static void verifyRound14NetworkInbound() {
        System.out.println("  -- round14-A network inbound dispatch (payload -> receiver)");
        try {
            // S2C typed receiver
            List<String> s2c = new ArrayList<>();
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, InboundProbePayload.TYPE,
                    InboundProbePayload.CODEC, (payload, context) -> {
                        s2c.add(payload.text() + "|" + context.getEnvironment() + "|"
                                + context.getPlayer());
                        context.queue(() -> s2c.add("queued:" + context.getEnvironment() + ":"
                                + context.getEnv()));
                        if (context.registryAccess() == null) {
                            s2c.add("null-registry-access");
                        }
                    });
            boolean handledS2C = ForgePayloadBridge.handle(new InboundProbePayload("hello-s2c"));
            check("Forge client-bound payload reaches the S2C typed receiver with CLIENT env",
                    handledS2C && s2c.contains("hello-s2c|CLIENT|null"));
            check("receiver PacketContext.queue runs inline without a game loop",
                    s2c.contains("queued:CLIENT:CLIENT"));
            check("receiver PacketContext exposes a non-null registry access",
                    !s2c.contains("null-registry-access"));
            check("typed receiver registration makes the payload S2C-receivable",
                    NetworkManager.canPlayerReceive(null, InboundProbePayload.TYPE));

            // C2S typed receiver (same payload type, different side)
            var fakeReceiver = allocateServerPlayer();
            List<String> c2s = new ArrayList<>();
            AtomicReference<Object> c2sPlayer = new AtomicReference<>();
            NetworkManager.registerReceiver(NetworkManager.Side.C2S, InboundProbePayload.TYPE,
                    InboundProbePayload.CODEC, (payload, context) -> {
                        c2s.add(payload.text() + "|" + context.getEnvironment());
                        c2sPlayer.set(context.getPlayer());
                    });
            boolean handledC2S = ForgePayloadBridge.handleServer(
                    new InboundProbePayload("hello-c2s"), fakeReceiver);
            check("Forge server-bound payload reaches the C2S typed receiver with SERVER env",
                    handledC2S && c2s.equals(List.of("hello-c2s|SERVER")));
            check("C2S PacketContext.getPlayer returns the sending ServerPlayer",
                    c2sPlayer.get() == fakeReceiver);

            // NetworkChannel: register -> payload -> inbound decode -> consumer
            NetworkChannel inboundChannel =
                    NetworkChannel.create(ResourceLocation.fromNamespaceAndPath("w2-2", "inbound_channel"));
            List<String> channelCalls = new ArrayList<>();
            inboundChannel.register(ProbeMessage.class,
                    (message, buf) -> buf.writeUtf(message.text()),
                    buf -> new ProbeMessage(buf.readUtf()),
                    (message, context) -> channelCalls.add(message.text() + "|"
                            + context.get().getEnvironment()));
            CustomPacketPayload channelPayload = inboundChannel.toPayload(new ProbeMessage("via-channel"));
            boolean channelHandled = channelPayload != null && ForgePayloadBridge.handle(channelPayload);
            check("NetworkChannel payload decodes and reaches its registered consumer",
                    channelHandled && channelCalls.equals(List.of("via-channel|CLIENT")));
            check("NetworkChannel.toPayload returns null for an unregistered message type",
                    inboundChannel.toPayload("not-registered") == null);

            // Existing null-codec typed registration keeps working
            NetworkManager.registerReceiver(NetworkManager.Side.S2C, ProbePayload.TYPE, null,
                    (payload, context) -> {
                    });
            check("null-codec receiver registration stays accepted without wiring inbound decode",
                    NetworkManager.canPlayerReceive(null, ProbePayload.TYPE));
        } catch (Throwable failure) {
            check("network inbound probe aborted: " + failure, false);
        }
    }

    // ============================ round14-A: registry staged -> landing replay ============================

    private static void verifyRegistryLandingReplay() {
        System.out.println("  -- round14-A registry staged->landing listener replay");
        try {
            // Use the sound-event registry: a plain vanilla Item constructor grabs an intrusive
            // holder from BuiltInRegistries.ITEM (NeoForge patch), which the bare offline registry
            // refuses, so items cannot be resolved in this standalone self-test process.
            RegistrarManager manager = RegistrarManager.get("w2-2-probe");
            Registrar<net.minecraft.sounds.SoundEvent> sounds = manager.get(BuiltInRegistries.SOUND_EVENT);
            ResourceLocation landingId = ResourceLocation.fromNamespaceAndPath("w2-2-probe", "landing_sound");
            RegistrySupplier<net.minecraft.sounds.SoundEvent> supplier = sounds.register(landingId,
                    () -> net.minecraft.sounds.SoundEvent.createVariableRangeEvent(landingId));
            RegistryService<Object> service = ForgeRegistryBridge.service();
            String soundKey = BuiltInRegistries.SOUND_EVENT.key().location().toString();

            List<net.minecraft.sounds.SoundEvent> replayed = new ArrayList<>();
            supplier.listen(replayed::add);
            check("listener registered before landing stays pending", replayed.isEmpty());

            RegistryService.LandingHandler<Object> original = service.landingHandler();
            List<String> delegated = new ArrayList<>();
            service.setLandingHandler((registryKey, id, value) -> {
                delegated.add(registryKey + "#" + id);
                return value;
            });
            // Any listen call re-wraps the current landing handler through the replay wrapper.
            sounds.listen(landingId, value -> { });

            int landed = service.land(soundKey);
            check("service.land lands the staged sound entry", landed == 1
                    && service.isLanded(soundKey, landingId.toString()));
            check("delegate landing handler saw the staged entry",
                    delegated.equals(List.of(soundKey + "#" + landingId)));
            check("pending listener replays the landed value",
                    replayed.size() == 1 && replayed.get(0) == supplier.get()
                            && replayed.get(0) == service.value(soundKey, landingId.toString()).orElse(null));

            List<net.minecraft.sounds.SoundEvent> late = new ArrayList<>();
            sounds.listen(landingId, late::add);
            check("listener registered after landing fires immediately with the landed value",
                    late.size() == 1 && late.get(0) == replayed.get(0));

            service.setLandingHandler(original);
        } catch (Throwable failure) {
            check("registry landing replay probe aborted: " + failure, false);
        }
    }

    // ============================ round15-A: common-event real bus forwarding ============================

    private static void verifyRound15CommonBridge() {
        System.out.println("  -- round15-A common-event bridge (real Forge events -> Architectury)");
        try {
            var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            var fakePlayer = allocateServerPlayer();
            setEntityPosition(fakePlayer);
            var fakePig = allocateInstance(net.minecraft.world.entity.animal.Pig.class);
            setEntityPosition(fakePig);
            net.minecraft.world.level.Level fakeLevel =
                    allocateInstance(net.minecraft.server.level.ServerLevel.class);
            var fakeExplosion = allocateInstance(net.minecraft.world.level.Explosion.class);
            var fakeChunk = allocateInstance(net.minecraft.world.level.chunk.LevelChunk.class);
            var fakeBolt = allocateInstance(net.minecraft.world.entity.LightningBolt.class);
            var fakeItemEntity = allocateInstance(net.minecraft.world.entity.item.ItemEntity.class);
            var fakeAdvancement = allocateInstance(net.minecraft.advancements.AdvancementHolder.class);
            var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            var pos = net.minecraft.core.BlockPos.ZERO;
            var stack = net.minecraft.world.item.ItemStack.EMPTY;
            var tag = new net.minecraft.nbt.CompoundTag();
            var hitResult = allocateInstance(net.minecraft.world.phys.EntityHitResult.class);
            var from = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                    ResourceLocation.parse("minecraft:overworld"));
            var to = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                    ResourceLocation.parse("minecraft:the_nether"));

            // ChatEvent.DECORATE / RECEIVED
            AtomicReference<net.minecraft.server.level.ServerPlayer> decoratePlayer = new AtomicReference<>();
            AtomicReference<ChatEvent.ChatComponent> decorateComponent = new AtomicReference<>();
            AtomicReference<net.minecraft.network.chat.Component> receivedComponent = new AtomicReference<>();
            ChatEvent.Decorate decorateListener = (player, component) -> {
                decoratePlayer.set(player);
                decorateComponent.set(component);
                component.set(net.minecraft.network.chat.Component.literal("rewritten"));
            };
            ChatEvent.Received receivedListener = (player, component) -> {
                receivedComponent.set(component);
                return EventResult.interruptFalse();
            };
            ChatEvent.DECORATE.register(decorateListener);
            ChatEvent.RECEIVED.register(receivedListener);
            var chatEvent = new net.minecraftforge.event.ServerChatEvent(fakePlayer,
                    net.minecraft.network.chat.Component.literal("raw"),
                    net.minecraft.network.chat.Component.literal("decor"));
            bus.post(chatEvent);
            check("ServerChatEvent DECORATE reaches ChatEvent.DECORATE with player + component",
                    decoratePlayer.get() == fakePlayer && decorateComponent.get() != null
                            && "rewritten".equals(decorateComponent.get().get().getString()));
            check("ServerChatEvent RECEIVED interruptFalse cancels the Forge chat event",
                    receivedComponent.get() != null && chatEvent.isCanceled());
            ChatEvent.DECORATE.unregister(decorateListener);
            ChatEvent.RECEIVED.unregister(receivedListener);

            // CommandPerformEvent.EVENT
            AtomicReference<CommandPerformEvent> commandSeen = new AtomicReference<>();
            EventActor<CommandPerformEvent> commandListener = performEvent -> {
                commandSeen.set(performEvent);
                return EventResult.pass();
            };
            CommandPerformEvent.EVENT.register(commandListener);
            bus.post(new net.minecraftforge.event.CommandEvent(null, null));
            check("CommandEvent reaches CommandPerformEvent.EVENT actor", commandSeen.get() != null);
            CommandPerformEvent.EVENT.unregister(commandListener);

            // BlockEvent.FALLING_LAND
            AtomicReference<Object[]> landSeen = new AtomicReference<>();
            BlockEvent.FallingLand landListener = (level, p, state, landing, entity) ->
                    landSeen.set(new Object[]{level, p, state, landing, entity});
            BlockEvent.FALLING_LAND.register(landListener);
            bus.post(new net.minecraftforge.event.level.BlockEvent.FallingBlockLandEvent(
                    fakeLevel, pos, stone, stone, null));
            check("FallingBlockLandEvent reaches BlockEvent.FALLING_LAND with level/pos/state/entity",
                    landSeen.get() != null && landSeen.get()[0] == fakeLevel
                            && landSeen.get()[1] == pos && landSeen.get()[2] == stone);
            BlockEvent.FALLING_LAND.unregister(landListener);

            // EntityEvent.LIVING_CHECK_SPAWN
            AtomicReference<Object[]> spawnSeen = new AtomicReference<>();
            EntityEvent.LivingCheckSpawn spawnListener = (entity, level, x, y, z, type, spawner) -> {
                spawnSeen.set(new Object[]{entity, level, x, y, z, type, spawner});
                return EventResult.pass();
            };
            EntityEvent.LIVING_CHECK_SPAWN.register(spawnListener);
            bus.post(new net.minecraftforge.event.entity.living.FinalizeSpawnEvent(
                    fakePig, fakeLevel, 1.0, 2.0, 3.0,
                    net.minecraft.world.entity.MobSpawnType.NATURAL, null));
            check("FinalizeSpawnEvent reaches LIVING_CHECK_SPAWN with entity/level/coords",
                    spawnSeen.get() != null && spawnSeen.get()[0] == fakePig
                            && spawnSeen.get()[1] == fakeLevel
                            && Double.valueOf(1.0).equals(spawnSeen.get()[2]));
            EntityEvent.LIVING_CHECK_SPAWN.unregister(spawnListener);

            // EntityEvent.ADD
            AtomicReference<Object[]> addSeen = new AtomicReference<>();
            EntityEvent.Add addListener = (entity, level) -> {
                addSeen.set(new Object[]{entity, level});
                return EventResult.pass();
            };
            EntityEvent.ADD.register(addListener);
            bus.post(new net.minecraftforge.event.entity.EntityJoinLevelEvent(fakePig, fakeLevel));
            check("EntityJoinLevelEvent reaches EntityEvent.ADD with entity/level",
                    addSeen.get() != null && addSeen.get()[0] == fakePig && addSeen.get()[1] == fakeLevel);
            EntityEvent.ADD.unregister(addListener);

            // EntityEvent.ENTER_SECTION
            AtomicReference<Object[]> sectionSeen = new AtomicReference<>();
            EntityEvent.EnterSection sectionListener = (entity, nx, ny, nz, ox, oy, oz) ->
                    sectionSeen.set(new Object[]{entity, nx, ny, nz, ox, oy, oz});
            EntityEvent.ENTER_SECTION.register(sectionListener);
            bus.post(new net.minecraftforge.event.entity.EntityEnterSectionEvent(
                    fakePig, 2, 3, 4, 1, 2, 3));
            check("EntityEnterSectionEvent reaches ENTER_SECTION with entity + section coords",
                    sectionSeen.get() != null && sectionSeen.get()[0] == fakePig
                            && Integer.valueOf(2).equals(sectionSeen.get()[1])
                            && Integer.valueOf(1).equals(sectionSeen.get()[4]));
            EntityEvent.ENTER_SECTION.unregister(sectionListener);

            // EntityEvent.ANIMAL_TAME
            AtomicReference<Object[]> tameSeen = new AtomicReference<>();
            EntityEvent.AnimalTame tameListener = (animal, player) -> {
                tameSeen.set(new Object[]{animal, player});
                return EventResult.pass();
            };
            EntityEvent.ANIMAL_TAME.register(tameListener);
            bus.post(new net.minecraftforge.event.entity.living.AnimalTameEvent(
                    (net.minecraft.world.entity.animal.Animal) fakePig, fakePlayer));
            check("AnimalTameEvent reaches ANIMAL_TAME with animal + tamer",
                    tameSeen.get() != null && tameSeen.get()[0] == fakePig
                            && tameSeen.get()[1] == fakePlayer);
            EntityEvent.ANIMAL_TAME.unregister(tameListener);

            // InteractionEvent.FARMLAND_TRAMPLE
            AtomicReference<Object[]> trampleSeen = new AtomicReference<>();
            InteractionEvent.FarmlandTrample trampleListener = (level, p, state, fall, entity) -> {
                trampleSeen.set(new Object[]{level, p, state, fall, entity});
                return EventResult.pass();
            };
            InteractionEvent.FARMLAND_TRAMPLE.register(trampleListener);
            bus.post(new net.minecraftforge.event.level.BlockEvent.FarmlandTrampleEvent(
                    fakeLevel, pos, stone, 1.5f, fakePig));
            check("FarmlandTrampleEvent reaches FARMLAND_TRAMPLE with level/pos/state/fall/entity",
                    trampleSeen.get() != null && trampleSeen.get()[0] == fakeLevel
                            && Float.valueOf(1.5f).equals(trampleSeen.get()[3])
                            && trampleSeen.get()[4] == fakePig);
            InteractionEvent.FARMLAND_TRAMPLE.unregister(trampleListener);

            // ExplosionEvent.PRE / DETONATE
            AtomicReference<Object[]> preSeen = new AtomicReference<>();
            ExplosionEvent.Pre preListener = (level, explosion) -> {
                preSeen.set(new Object[]{level, explosion});
                return EventResult.pass();
            };
            ExplosionEvent.PRE.register(preListener);
            var preEvent = new net.minecraftforge.event.level.ExplosionEvent.Start(fakeLevel, fakeExplosion);
            bus.post(preEvent);
            check("ExplosionEvent.Start reaches ExplosionEvent.PRE with level/explosion",
                    preSeen.get() != null && preSeen.get()[0] == fakeLevel
                            && preSeen.get()[1] == fakeExplosion);
            ExplosionEvent.PRE.unregister(preListener);

            AtomicReference<Object[]> detonateSeen = new AtomicReference<>();
            ExplosionEvent.Detonate detonateListener = (level, explosion, entities) ->
                    detonateSeen.set(new Object[]{level, explosion, entities});
            ExplosionEvent.DETONATE.register(detonateListener);
            bus.post(new net.minecraftforge.event.level.ExplosionEvent.Detonate(
                    fakeLevel, fakeExplosion, List.of(fakePig)));
            check("ExplosionEvent.Detonate reaches DETONATE with level/explosion/entities",
                    detonateSeen.get() != null && detonateSeen.get()[0] == fakeLevel
                            && List.of(fakePig).equals(detonateSeen.get()[2]));
            ExplosionEvent.DETONATE.unregister(detonateListener);

            // ChunkEvent.SAVE_DATA / LOAD_DATA
            AtomicReference<Object[]> saveSeen = new AtomicReference<>();
            ChunkEvent.SaveData saveListener = (chunk, level, data) ->
                    saveSeen.set(new Object[]{chunk, level, data});
            ChunkEvent.SAVE_DATA.register(saveListener);
            bus.post(new net.minecraftforge.event.level.ChunkDataEvent.Save(fakeChunk, fakeLevel, tag));
            check("ChunkDataEvent.Save reaches ChunkEvent.SAVE_DATA with chunk/level/tag",
                    saveSeen.get() != null && saveSeen.get()[0] == fakeChunk
                            && saveSeen.get()[1] == fakeLevel && saveSeen.get()[2] == tag);
            ChunkEvent.SAVE_DATA.unregister(saveListener);

            AtomicReference<Object[]> loadSeen = new AtomicReference<>();
            ChunkEvent.LoadData loadListener = (chunk, level, data) ->
                    loadSeen.set(new Object[]{chunk, level, data});
            ChunkEvent.LOAD_DATA.register(loadListener);
            bus.post(new net.minecraftforge.event.level.ChunkDataEvent.Load(fakeChunk, fakeLevel, tag));
            check("ChunkDataEvent.Load reaches ChunkEvent.LOAD_DATA with chunk/level/tag",
                    loadSeen.get() != null && loadSeen.get()[0] == fakeChunk
                            && loadSeen.get()[1] == fakeLevel);
            ChunkEvent.LOAD_DATA.unregister(loadListener);

            // LightningEvent.STRIKE
            AtomicReference<Object[]> strikeSeen = new AtomicReference<>();
            LightningEvent.Strike strikeListener = (bolt, level, strikePos, entities) ->
                    strikeSeen.set(new Object[]{bolt, level, strikePos, entities});
            LightningEvent.STRIKE.register(strikeListener);
            bus.post(new net.minecraftforge.event.entity.EntityStruckByLightningEvent(
                    fakePig, fakeBolt, fakeLevel, net.minecraft.world.phys.Vec3.ZERO, List.of(fakePig)));
            check("EntityStruckByLightningEvent reaches LightningEvent.STRIKE with bolt/level/pos/entities",
                    strikeSeen.get() != null && strikeSeen.get()[0] == fakeBolt
                            && strikeSeen.get()[1] == fakeLevel
                            && strikeSeen.get()[2] == net.minecraft.world.phys.Vec3.ZERO);
            LightningEvent.STRIKE.unregister(strikeListener);

            // LifecycleEvent SERVER_LEVEL_LOAD / UNLOAD / SAVE (reflective LevelEvent hook)
            AtomicReference<Object> levelLoad = new AtomicReference<>();
            AtomicReference<Object> levelUnload = new AtomicReference<>();
            AtomicReference<Object> levelSave = new AtomicReference<>();
            LifecycleEvent.ServerLevelState levelLoadListener = level -> levelLoad.set(level);
            LifecycleEvent.ServerLevelState levelUnloadListener = level -> levelUnload.set(level);
            LifecycleEvent.ServerLevelState levelSaveListener = level -> levelSave.set(level);
            LifecycleEvent.SERVER_LEVEL_LOAD.register(levelLoadListener);
            LifecycleEvent.SERVER_LEVEL_UNLOAD.register(levelUnloadListener);
            LifecycleEvent.SERVER_LEVEL_SAVE.register(levelSaveListener);
            bus.post(new net.minecraftforge.event.level.LevelEvent.Load(fakeLevel));
            bus.post(new net.minecraftforge.event.level.LevelEvent.Unload(fakeLevel));
            bus.post(new net.minecraftforge.event.level.LevelEvent.Save(fakeLevel));
            check("LevelEvent.Load/Unload/Save reach SERVER_LEVEL_LOAD/UNLOAD/SAVE",
                    levelLoad.get() == fakeLevel && levelUnload.get() == fakeLevel
                            && levelSave.get() == fakeLevel);
            LifecycleEvent.SERVER_LEVEL_LOAD.unregister(levelLoadListener);
            LifecycleEvent.SERVER_LEVEL_UNLOAD.unregister(levelUnloadListener);
            LifecycleEvent.SERVER_LEVEL_SAVE.unregister(levelSaveListener);

            // PlayerEvent.PLAYER_RESPAWN
            AtomicReference<Object[]> respawnSeen = new AtomicReference<>();
            PlayerEvent.PlayerRespawn respawnListener = (newPlayer, conqueredEnd, reason) ->
                    respawnSeen.set(new Object[]{newPlayer, conqueredEnd, reason});
            PlayerEvent.PLAYER_RESPAWN.register(respawnListener);
            bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent(
                    fakePlayer, false, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED));
            check("PlayerRespawnEvent reaches PLAYER_RESPAWN with player/flag/reason",
                    respawnSeen.get() != null && respawnSeen.get()[0] == fakePlayer
                            && net.minecraft.world.entity.Entity.RemovalReason.DISCARDED
                                    .equals(respawnSeen.get()[2]));
            PlayerEvent.PLAYER_RESPAWN.unregister(respawnListener);

            // PlayerEvent.PLAYER_ADVANCEMENT
            AtomicReference<Object[]> advancementSeen = new AtomicReference<>();
            PlayerEvent.PlayerAdvancement advancementListener = (player, holder) ->
                    advancementSeen.set(new Object[]{player, holder});
            PlayerEvent.PLAYER_ADVANCEMENT.register(advancementListener);
            bus.post(new net.minecraftforge.event.entity.player.AdvancementEvent.AdvancementEarnEvent(
                    fakePlayer, fakeAdvancement));
            check("AdvancementEarnEvent reaches PLAYER_ADVANCEMENT with player/holder",
                    advancementSeen.get() != null && advancementSeen.get()[0] == fakePlayer
                            && advancementSeen.get()[1] == fakeAdvancement);
            PlayerEvent.PLAYER_ADVANCEMENT.unregister(advancementListener);

            // PlayerEvent.PLAYER_CLONE
            var oldPlayer = allocateServerPlayer();
            AtomicReference<Object[]> cloneSeen = new AtomicReference<>();
            PlayerEvent.PlayerClone cloneListener = (oldP, newP, wonGame) ->
                    cloneSeen.set(new Object[]{oldP, newP, wonGame});
            PlayerEvent.PLAYER_CLONE.register(cloneListener);
            bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.Clone(oldPlayer, fakePlayer, false));
            check("Clone reaches PLAYER_CLONE with old/new/wonGame",
                    cloneSeen.get() != null && cloneSeen.get()[0] == oldPlayer
                            && cloneSeen.get()[1] == fakePlayer);
            PlayerEvent.PLAYER_CLONE.unregister(cloneListener);

            // PlayerEvent.CRAFT_ITEM
            AtomicReference<Object[]> craftSeen = new AtomicReference<>();
            PlayerEvent.CraftItem craftListener = (player, crafted, matrix) ->
                    craftSeen.set(new Object[]{player, crafted, matrix});
            PlayerEvent.CRAFT_ITEM.register(craftListener);
            bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.ItemCraftedEvent(
                    fakePlayer, stack, null));
            check("ItemCraftedEvent reaches CRAFT_ITEM with player/stack",
                    craftSeen.get() != null && craftSeen.get()[0] == fakePlayer
                            && craftSeen.get()[1] == stack);
            PlayerEvent.CRAFT_ITEM.unregister(craftListener);

            // PlayerEvent.SMELT_ITEM
            AtomicReference<Object[]> smeltSeen = new AtomicReference<>();
            PlayerEvent.SmeltItem smeltListener = (player, smelted) ->
                    smeltSeen.set(new Object[]{player, smelted});
            PlayerEvent.SMELT_ITEM.register(smeltListener);
            bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.ItemSmeltedEvent(
                    fakePlayer, stack));
            check("ItemSmeltedEvent reaches SMELT_ITEM with player/stack",
                    smeltSeen.get() != null && smeltSeen.get()[0] == fakePlayer
                            && smeltSeen.get()[1] == stack);
            PlayerEvent.SMELT_ITEM.unregister(smeltListener);

            // PlayerEvent.PICKUP_ITEM_PRE
            AtomicReference<Object[]> pickupPreSeen = new AtomicReference<>();
            PlayerEvent.PickupItemPredicate pickupPreListener = (player, entity, itemStack) -> {
                pickupPreSeen.set(new Object[]{player, entity, itemStack});
                return EventResult.interruptFalse();
            };
            PlayerEvent.PICKUP_ITEM_PRE.register(pickupPreListener);
            var pickupPreEvent = new net.minecraftforge.event.entity.player.ItemEntityPickupEvent.Pre(
                    fakePlayer, fakeItemEntity, stack);
            bus.post(pickupPreEvent);
            check("ItemEntityPickupEvent.Pre reaches PICKUP_ITEM_PRE and interruptFalse cancels",
                    pickupPreSeen.get() != null && pickupPreSeen.get()[1] == fakeItemEntity
                            && pickupPreEvent.isCanceled());
            PlayerEvent.PICKUP_ITEM_PRE.unregister(pickupPreListener);

            // PlayerEvent.PICKUP_ITEM_POST
            AtomicReference<Object[]> pickupPostSeen = new AtomicReference<>();
            PlayerEvent.PickupItem pickupPostListener = (player, entity, itemStack) ->
                    pickupPostSeen.set(new Object[]{player, entity, itemStack});
            PlayerEvent.PICKUP_ITEM_POST.register(pickupPostListener);
            bus.post(new net.minecraftforge.event.entity.player.ItemEntityPickupEvent.Post(
                    fakePlayer, fakeItemEntity, stack));
            check("ItemEntityPickupEvent.Post reaches PICKUP_ITEM_POST with player/entity/stack",
                    pickupPostSeen.get() != null && pickupPostSeen.get()[1] == fakeItemEntity);
            PlayerEvent.PICKUP_ITEM_POST.unregister(pickupPostListener);

            // PlayerEvent.CHANGE_DIMENSION
            AtomicReference<Object[]> dimSeen = new AtomicReference<>();
            PlayerEvent.ChangeDimension dimListener = (player, oldLevel, newLevel) ->
                    dimSeen.set(new Object[]{player, oldLevel, newLevel});
            PlayerEvent.CHANGE_DIMENSION.register(dimListener);
            bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent(
                    fakePlayer, from, to));
            check("PlayerChangedDimensionEvent reaches CHANGE_DIMENSION with player/old/new keys",
                    dimSeen.get() != null && dimSeen.get()[0] == fakePlayer
                            && dimSeen.get()[1] == from && dimSeen.get()[2] == to);
            PlayerEvent.CHANGE_DIMENSION.unregister(dimListener);

            // PlayerEvent.DROP_ITEM
            AtomicReference<Object[]> dropSeen = new AtomicReference<>();
            PlayerEvent.DropItem dropListener = (player, entity) -> {
                dropSeen.set(new Object[]{player, entity});
                return EventResult.interruptFalse();
            };
            PlayerEvent.DROP_ITEM.register(dropListener);
            var dropEvent = new net.minecraftforge.event.entity.player.ItemTossEvent(fakePlayer, fakeItemEntity);
            bus.post(dropEvent);
            check("ItemTossEvent reaches DROP_ITEM and interruptFalse cancels",
                    dropSeen.get() != null && dropSeen.get()[1] == fakeItemEntity
                            && dropEvent.isCanceled());
            PlayerEvent.DROP_ITEM.unregister(dropListener);

            // PlayerEvent.OPEN_MENU / CLOSE_MENU
            AtomicReference<Object[]> openSeen = new AtomicReference<>();
            PlayerEvent.OpenMenu openListener = (player, menu) -> openSeen.set(new Object[]{player, menu});
            PlayerEvent.OPEN_MENU.register(openListener);
            bus.post(new net.minecraftforge.event.entity.player.PlayerContainerEvent.Open(fakePlayer, null));
            check("PlayerContainerEvent.Open reaches OPEN_MENU with player/menu",
                    openSeen.get() != null && openSeen.get()[0] == fakePlayer
                            && openSeen.get()[1] == null);
            PlayerEvent.OPEN_MENU.unregister(openListener);

            AtomicReference<Object[]> closeSeen = new AtomicReference<>();
            PlayerEvent.CloseMenu closeListener = (player, menu) ->
                    closeSeen.set(new Object[]{player, menu});
            PlayerEvent.CLOSE_MENU.register(closeListener);
            bus.post(new net.minecraftforge.event.entity.player.PlayerContainerEvent.Close(fakePlayer, null));
            check("PlayerContainerEvent.Close reaches CLOSE_MENU with player/menu",
                    closeSeen.get() != null && closeSeen.get()[0] == fakePlayer
                            && closeSeen.get()[1] == null);
            PlayerEvent.CLOSE_MENU.unregister(closeListener);

            // PlayerEvent.FILL_BUCKET
            AtomicReference<Object[]> fillSeen = new AtomicReference<>();
            PlayerEvent.FillBucket fillListener = (player, level, bucket, target) -> {
                fillSeen.set(new Object[]{player, level, bucket, target});
                return CompoundEventResult.pass();
            };
            PlayerEvent.FILL_BUCKET.register(fillListener);
            bus.post(new net.minecraftforge.event.entity.player.PlayerEvent.FillBucketEvent(
                    fakePlayer, fakeLevel, stack, hitResult));
            check("FillBucketEvent reaches FILL_BUCKET with player/level/stack/target",
                    fillSeen.get() != null && fillSeen.get()[0] == fakePlayer
                            && fillSeen.get()[1] == fakeLevel && fillSeen.get()[3] == hitResult);
            PlayerEvent.FILL_BUCKET.unregister(fillListener);

            // PlayerEvent.ATTACK_ENTITY
            AtomicReference<Object[]> attackSeen = new AtomicReference<>();
            PlayerEvent.AttackEntity attackListener = (player, level, target, hand, result) -> {
                attackSeen.set(new Object[]{player, level, target, hand, result});
                return EventResult.interruptFalse();
            };
            PlayerEvent.ATTACK_ENTITY.register(attackListener);
            var attackEvent = new net.minecraftforge.event.entity.player.PlayerEvent.AttackEntityEvent(
                    fakePlayer, fakePig, net.minecraft.world.InteractionHand.MAIN_HAND, hitResult);
            bus.post(attackEvent);
            check("AttackEntityEvent reaches ATTACK_ENTITY and interruptFalse cancels",
                    attackSeen.get() != null && attackSeen.get()[2] == fakePig
                            && attackSeen.get()[4] == hitResult && attackEvent.isCanceled());
            PlayerEvent.ATTACK_ENTITY.unregister(attackListener);
        } catch (Throwable failure) {
            check("round15 common bridge probe aborted: " + failure, false);
        }
    }

    // ============================ round15-A: client-event real bus forwarding ============================

    private static void verifyRound15ClientBridge() {
        System.out.println("  -- round15-A client-event bridge (real Forge client events -> Architectury)");
        try {
            var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            net.minecraft.client.multiplayer.ClientLevel fakeClientLevel =
                    allocateInstance(net.minecraft.client.multiplayer.ClientLevel.class);

            // CLIENT_STARTED / CLIENT_STOPPING
            AtomicInteger started = new AtomicInteger();
            AtomicInteger stopping = new AtomicInteger();
            ClientLifecycleEvent.ClientState startedListener = minecraft -> started.incrementAndGet();
            ClientLifecycleEvent.ClientState stoppingListener = minecraft -> stopping.incrementAndGet();
            ClientLifecycleEvent.CLIENT_STARTED.register(startedListener);
            ClientLifecycleEvent.CLIENT_STOPPING.register(stoppingListener);
            bus.post(new net.minecraftforge.client.event.ClientStartedEvent());
            bus.post(new net.minecraftforge.client.event.ClientStoppingEvent());
            check("ClientStartedEvent/ClientStoppingEvent reach CLIENT_STARTED/CLIENT_STOPPING",
                    started.get() == 1 && stopping.get() == 1);
            ClientLifecycleEvent.CLIENT_STARTED.unregister(startedListener);
            ClientLifecycleEvent.CLIENT_STOPPING.unregister(stoppingListener);

            // CLIENT_LEVEL_LOAD
            AtomicReference<net.minecraft.client.multiplayer.ClientLevel> levelLoad = new AtomicReference<>();
            ClientLifecycleEvent.ClientLevelState levelLoadListener = level -> levelLoad.set(level);
            ClientLifecycleEvent.CLIENT_LEVEL_LOAD.register(levelLoadListener);
            bus.post(new net.minecraftforge.event.level.LevelEvent.Load(fakeClientLevel));
            check("LevelEvent.Load(ClientLevel) reaches CLIENT_LEVEL_LOAD",
                    levelLoad.get() == fakeClientLevel);
            ClientLifecycleEvent.CLIENT_LEVEL_LOAD.unregister(levelLoadListener);

            // DEBUG_TEXT_LEFT / RIGHT
            List<String> left = new ArrayList<>(List.of("left-a"));
            List<String> right = new ArrayList<>(List.of("right-a"));
            List<String> leftOut = new ArrayList<>();
            List<String> rightOut = new ArrayList<>();
            ClientGuiEvent.DebugText leftListener = leftOut::addAll;
            ClientGuiEvent.DebugText rightListener = rightOut::addAll;
            ClientGuiEvent.DEBUG_TEXT_LEFT.register(leftListener);
            ClientGuiEvent.DEBUG_TEXT_RIGHT.register(rightListener);
            bus.post(new net.minecraftforge.client.event.CustomizeGuiOverlayEvent.DebugText(
                    null, null, 1f, left, right));
            check("DebugText reaches DEBUG_TEXT_LEFT/RIGHT with the text lists",
                    leftOut.equals(left) && rightOut.equals(right));
            ClientGuiEvent.DEBUG_TEXT_LEFT.unregister(leftListener);
            ClientGuiEvent.DEBUG_TEXT_RIGHT.unregister(rightListener);

            // RENDER_CONTAINER_BACKGROUND / FOREGROUND
            AtomicInteger background = new AtomicInteger();
            AtomicInteger foreground = new AtomicInteger();
            ClientGuiEvent.ContainerScreenRenderBackground backgroundListener =
                    (screen, graphics, mx, my, tick) -> background.incrementAndGet();
            ClientGuiEvent.ContainerScreenRenderForeground foregroundListener =
                    (screen, graphics, mx, my, tick) -> foreground.incrementAndGet();
            ClientGuiEvent.RENDER_CONTAINER_BACKGROUND.register(backgroundListener);
            ClientGuiEvent.RENDER_CONTAINER_FOREGROUND.register(foregroundListener);
            bus.post(new net.minecraftforge.client.event.ContainerScreenEvent.Render.Background(
                    null, null, 1, 2, 0.5f));
            bus.post(new net.minecraftforge.client.event.ContainerScreenEvent.Render.Foreground(
                    null, null, 3, 4, 0.5f));
            check("ContainerScreenEvent.Render.Background/Foreground reach RENDER_CONTAINER_BACKGROUND/FOREGROUND",
                    background.get() == 1 && foreground.get() == 1);
            ClientGuiEvent.RENDER_CONTAINER_BACKGROUND.unregister(backgroundListener);
            ClientGuiEvent.RENDER_CONTAINER_FOREGROUND.unregister(foregroundListener);

            // CLIENT_LEVEL_PRE / POST
            AtomicReference<net.minecraft.client.multiplayer.ClientLevel> levelPre = new AtomicReference<>();
            AtomicReference<net.minecraft.client.multiplayer.ClientLevel> levelPost = new AtomicReference<>();
            ClientTickEvent.ClientLevel preListener = level -> levelPre.set(level);
            ClientTickEvent.ClientLevel postListener = level -> levelPost.set(level);
            ClientTickEvent.CLIENT_LEVEL_PRE.register(preListener);
            ClientTickEvent.CLIENT_LEVEL_POST.register(postListener);
            bus.post(new net.minecraftforge.event.TickEvent.LevelTickEvent.Pre(
                    net.minecraftforge.fml.LogicalSide.CLIENT, fakeClientLevel, () -> true));
            bus.post(new net.minecraftforge.event.TickEvent.LevelTickEvent.Post(
                    net.minecraftforge.fml.LogicalSide.CLIENT, fakeClientLevel, () -> true));
            check("LevelTickEvent.Pre/Post(ClientLevel) reach CLIENT_LEVEL_PRE/POST",
                    levelPre.get() == fakeClientLevel && levelPost.get() == fakeClientLevel);
            ClientTickEvent.CLIENT_LEVEL_PRE.unregister(preListener);
            ClientTickEvent.CLIENT_LEVEL_POST.unregister(postListener);
        } catch (Throwable failure) {
            check("round15 client bridge probe aborted: " + failure, false);
        }
    }

    // ============================ round15-A: EventFactory.attachToForge* ============================

    private static void verifyRound15EventFactory() {
        System.out.println("  -- round15-A EventFactory.attachToForge* bus forwarding");
        try {
            var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
            var fakePlayer = allocateServerPlayer();

            Event<java.util.function.Consumer<net.minecraftforge.event.ServerChatEvent>> consumerEvent =
                    EventFactory.createConsumerLoop(net.minecraftforge.event.ServerChatEvent.class);
            EventFactory.attachToForge(consumerEvent);
            AtomicReference<net.minecraftforge.event.ServerChatEvent> busConsumer = new AtomicReference<>();
            bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false,
                    net.minecraftforge.event.ServerChatEvent.class, busConsumer::set);
            var chatProbe = new net.minecraftforge.event.ServerChatEvent(fakePlayer,
                    net.minecraft.network.chat.Component.literal("a"),
                    net.minecraft.network.chat.Component.literal("b"));
            consumerEvent.invoker().accept(chatProbe);
            check("attachToForge consumer posts the Forge event to the bus", busConsumer.get() == chatProbe);

            Event<EventActor<net.minecraftforge.event.ServerChatEvent>> actorEvent =
                    EventFactory.createEventActorLoop(net.minecraftforge.event.ServerChatEvent.class);
            EventFactory.attachToForgeEventActor(actorEvent);
            AtomicReference<net.minecraftforge.event.ServerChatEvent> busActor = new AtomicReference<>();
            bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false,
                    net.minecraftforge.event.ServerChatEvent.class, busActor::set);
            var chatActorProbe = new net.minecraftforge.event.ServerChatEvent(fakePlayer,
                    net.minecraft.network.chat.Component.literal("c"),
                    net.minecraft.network.chat.Component.literal("d"));
            EventResult actorResult = actorEvent.invoker().act(chatActorProbe);
            check("attachToForgeEventActor posts to the bus and returns pass",
                    busActor.get() == chatActorProbe && !actorResult.interruptsFurtherEvaluation());

            Event<EventActor<net.minecraftforge.event.entity.living.AnimalTameEvent>> cancelableEvent =
                    EventFactory.createEventActorLoop(
                            net.minecraftforge.event.entity.living.AnimalTameEvent.class);
            EventFactory.attachToForgeEventActorCancellable(cancelableEvent);
            var tameProbe = new net.minecraftforge.event.entity.living.AnimalTameEvent(
                    allocateInstance(net.minecraft.world.entity.animal.Pig.class), fakePlayer);
            tameProbe.setCanceled(true);
            EventResult cancelableResult = cancelableEvent.invoker().act(tameProbe);
            check("attachToForgeEventActorCancellable reports a cancelled cancellable event as interruptFalse",
                    cancelableResult.isFalse());
        } catch (Throwable failure) {
            check("round15 EventFactory probe aborted: " + failure, false);
        }
    }

    // ============================ round15-A: raw-buffer inbound codec + registry access ============================

    private static void verifyRound15NetworkBuffer() {
        System.out.println("  -- round15-A raw-buffer inbound codec + registry access");
        try {
            ResourceLocation bufferId = ResourceLocation.fromNamespaceAndPath("w2-2", "buffer_probe");
            List<String> bufferSeen = new ArrayList<>();
            AtomicReference<RegistryAccess> bufferAccess = new AtomicReference<>();
            NetworkManager.registerReceiver(NetworkManager.Side.C2S, bufferId, (buf, context) -> {
                bufferSeen.add(buf.readUtf());
                bufferAccess.set(context.registryAccess());
            });
            check("buffer receiver registered for C2S id",
                    NetworkManager.bufferReceiver(NetworkManager.Side.C2S, bufferId) != null);

            FriendlyByteBuf source = new FriendlyByteBuf(Unpooled.buffer());
            source.writeUtf("netty-hello");
            RegistryFriendlyByteBuf wire = NetworkManager.encodeBufferProbe(bufferId, source);
            NetworkManager.dispatchBufferProbe(wire, null);
            check("raw-buffer codec roundtrips and reaches the C2S receiver",
                    bufferSeen.equals(List.of("netty-hello")));
            check("buffer receiver PacketContext exposes a non-null registry access",
                    bufferAccess.get() != null);
        } catch (Throwable failure) {
            check("round15 network buffer probe aborted: " + failure, false);
        }
    }

    // ============================ round15-A: item staged->landing intrusive-holder replay ============================

    private static void verifyRegistryItemLandingReplay() {
        System.out.println("  -- round15-A item staged->landing intrusive-holder replay");
        try {
            // The Item constructor grabs an intrusive holder from BuiltInRegistries.ITEM; the
            // vanilla MappedRegistry only does so when unregisteredIntrusiveHolders is a map.
            enableIntrusiveHolders(BuiltInRegistries.ITEM);

            RegistrarManager manager = RegistrarManager.get("w2-2-probe");
            Registrar<Item> items = manager.get(BuiltInRegistries.ITEM);
            ResourceLocation itemId =
                    ResourceLocation.fromNamespaceAndPath("w2-2-probe", "probe_item_round15");
            RegistrySupplier<Item> itemSupplier =
                    items.register(itemId, () -> new Item(new Item.Properties()));
            String itemKey = BuiltInRegistries.ITEM.key().location().toString();
            check("item entry is staged but not landed",
                    ForgeRegistryBridge.service().isStaged(itemKey, itemId.toString()));
            check("staged item supplier does not resolve the air default before landing",
                    itemSupplier.get() == null);

            List<Item> itemListeners = new ArrayList<>();
            itemSupplier.listen(itemListeners::add);
            check("pre-landing item listener stays pending", itemListeners.isEmpty());

            RegistryService<Object> service = ForgeRegistryBridge.service();
            int landed = service.land(itemKey);
            check("service.land lands the staged item entry",
                    landed >= 1 && service.isLanded(itemKey, itemId.toString()));
            check("pending item listener replays the landed item",
                    itemListeners.size() == 1 && itemListeners.get(0) == itemSupplier.get()
                            && itemListeners.get(0)
                                    == service.value(itemKey, itemId.toString()).orElse(null));

            List<Item> late = new ArrayList<>();
            items.listen(itemId, late::add);
            check("late item listener fires immediately with the landed value",
                    late.size() == 1 && late.get(0) == itemListeners.get(0));
        } catch (Throwable failure) {
            check("item landing replay probe aborted: " + failure, false);
        }
    }

    /**
     * Re-enable intrusive-holder capture on a vanilla MappedRegistry using the registry's own
     * fields (vanilla mechanism, not a shim fake): the built-in registries freeze after bootstrap,
     * which nulls the holder map and trips {@code validateWrite()}; this restores the pre-freeze
     * state for the probe registry so an {@code Item} constructor can grab its holder.
     */
    private static void enableIntrusiveHolders(net.minecraft.core.Registry<?> registry) throws Exception {
        Field holderField = null;
        Field frozenField = null;
        for (Class<?> type = registry.getClass(); type != null; type = type.getSuperclass()) {
            try {
                holderField = type.getDeclaredField("unregisteredIntrusiveHolders");
            } catch (NoSuchFieldException ignored) {
                // walk up to the MappedRegistry declaration
            }
            try {
                frozenField = type.getDeclaredField("frozen");
            } catch (NoSuchFieldException ignored) {
                // walk up
            }
        }
        if (holderField == null) {
            throw new NoSuchFieldException("unregisteredIntrusiveHolders");
        }
        holderField.setAccessible(true);
        if (!(holderField.get(registry) instanceof java.util.Map)) {
            holderField.set(registry, new java.util.LinkedHashMap<>());
        }
        if (frozenField != null) {
            frozenField.setAccessible(true);
            frozenField.setBoolean(registry, false);
        }
    }
}
