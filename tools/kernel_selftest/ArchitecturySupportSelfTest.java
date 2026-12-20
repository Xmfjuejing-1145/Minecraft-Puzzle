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
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;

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

        check("supplier exposes a resolved value", supplier.get() != null);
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
        check("deferred supplier resolves a staged value", a.get() != null && b.get() != null);

        check("registrar contains the staged entry", items.contains(probeId));
        check("registrar recognizes the staged value", items.containsValue(supplier.get()));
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

            // Level lifecycle: reflective hook skips when the forge-shim lacks LevelEvent; manual publish works
            check("LevelEvent classes are absent from the forge shim (hook skips safely)",
                    !EventHandler.levelEventsPresent());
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
            ChatEvent.RECEIVED.register((player, component) -> EventResult.interruptFalse());
            check("ChatEvent.RECEIVED invoker returns the listener result",
                    ChatEvent.RECEIVED.invoker()
                            .received(null, net.minecraft.network.chat.Component.literal("x")).isFalse());
            CommandPerformEvent perform = new CommandPerformEvent(null, null);
            CommandPerformEvent.EVENT.register(event -> EventResult.interruptFalse());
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
}
