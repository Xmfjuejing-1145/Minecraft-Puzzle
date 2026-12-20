/*
 * Minecraft Puzzle
 * Copyright (C) 2026 OMS Work!
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 *
 * Commercial license: see COMMERCIAL.md.
 * WIP / experimental: this project is incomplete; do not use for daily play.
 */
import dev.architectury.event.CompoundEventResult;
import dev.architectury.event.Event;
import dev.architectury.event.EventActor;
import dev.architectury.event.EventFactory;
import dev.architectury.event.EventHandler;
import dev.architectury.event.EventResult;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.networking.NetworkChannel;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.Registrar;
import dev.architectury.registry.registries.RegistrarManager;
import dev.architectury.registry.registries.RegistrySupplier;
import dev.architectury.utils.Env;
import dev.architectury.utils.EnvExecutor;
import net.minecraftforge.registries.ForgeRegistryBridge;
import io.netty.buffer.Unpooled;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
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
import java.util.concurrent.atomic.AtomicInteger;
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
        check("listener fires for the present entry", listened.size() == 1);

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

        System.out.println("[architectury-support] " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ============================ Forge-bus → Architectury event bridge (round13) ============================

    private static void verifyEventBridge() {
        check("EventHandler reports not initialized before init", !EventHandler.isInitialized());
        EventHandler.init();
        check("EventHandler reports initialized after init", EventHandler.isInitialized());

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
}
