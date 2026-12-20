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
package dev.architectury.networking;

import dev.architectury.utils.Env;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.payload.PayloadConnection;
import net.minecraftforge.network.payload.PayloadFlow;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Architectury network manager: per-side payload/buffer receiver registry and outbound dispatch.
 *
 * <p>Shape follows Architectury 13.x {@code dev.architectury.networking.NetworkManager}. Receivers
 * are kept in a side-keyed registry; outbound sends delegate to the existing Forge-family
 * {@link PacketDistributor} (real connection when a recipient/connection is present, guarded
 * otherwise).</p>
 *
 * <p><b>Inbound (round14-A)</b>: typed receivers registered through
 * {@link #registerReceiver(Side, CustomPacketPayload.Type, StreamCodec, NetworkReceiver)} (and
 * messages registered on {@link NetworkChannel}) are additionally bound to the Forge-family
 * payload channel {@code architectury:network} (built with
 * {@link ChannelBuilder#payloadChannel()}). When a payload reaches the process through the Forge
 * payload bridge ({@code ForgePayloadBridge.handle} on the client, {@code handleServer} on the
 * server, or the real connection bridge), the channel dispatches it to the matching receiver with
 * a {@link PacketContext} adapted from {@link CustomPayloadEvent.Context}:</p>
 * <ul>
 *   <li>{@code getPlayer()} — {@code context.getSender()} (the sending {@link ServerPlayer} on the
 *       server; {@code null} on the client);</li>
 *   <li>{@code queue(runnable)} — {@code context.enqueueWork(runnable)} (runs inline when already
 *       on the side's main thread or when no game loop is booted);</li>
 *   <li>{@code getEnvironment()} — {@link Env#CLIENT} when {@code context.isClientSide()}, else
 *       {@link Env#SERVER};</li>
 *   <li>{@code registryAccess()} — {@link RegistryAccess#EMPTY} (the shim context carries no
 *       registry access; recorded residual).</li>
 * </ul>
 * <p>The payload channel shim keys registered entries by payload type id only (no per-flow
 * table), so one entry per type id is bound and the arrival side decides which side's receiver
 * runs: client-side arrival → S2C receiver, server-side arrival → C2S receiver.</p>
 *
 * <p><b>诚实限制</b>：raw-buffer receivers ({@link #registerReceiver(Side, ResourceLocation, NetworkReceiver)})
 * 与 {@link #registerS2CPayloadType(ResourceLocation)} 仍无真实入站编解码（无 codec 可挂）；
 * 真实 Netty 管线上的收发仍属运行期验证范围（见 round14-D 报告）。</p>
 */
public final class NetworkManager {

    private NetworkManager() {
    }

    /** Network direction Architectury exposes to receivers. */
    public enum Side {
        /** Server -> client. */
        S2C,
        /** Client -> server. */
        C2S
    }

    /** Receiver for a decoded payload / buffer. */
    public interface NetworkReceiver<T> {

        /** Called when a payload arrives on the matching side. */
        void receive(T payload, PacketContext context);
    }

    /** Per-arrival context handed to a {@link NetworkReceiver}. */
    public interface PacketContext {

        /** Sender player; {@code null} when the arrival side has no player attached. */
        Player getPlayer();

        /** Queue a runnable onto the game/main thread. */
        void queue(Runnable runnable);

        /** Physical environment this arrival occurred on. */
        Env getEnvironment();

        /** Registry access captured at arrival. */
        RegistryAccess registryAccess();

        /** NeoForge distribution side derived from the environment. */
        default Dist getEnv() {
            return getEnvironment() == Env.CLIENT ? Dist.CLIENT : Dist.DEDICATED_SERVER;
        }
    }

    /** Internal buffer payload carrying the Architectury packet id and raw buffer outbound. */
    private record BufferPayload(ResourceLocation id, FriendlyByteBuf buffer)
            implements CustomPacketPayload {

        /** Shared payload type id for the raw-buffer channel (inbound codec key). */
        static final ResourceLocation CHANNEL_TYPE_ID =
                ResourceLocation.fromNamespaceAndPath("architectury", "buffer");

        private static final ConcurrentHashMap<ResourceLocation, Type<BufferPayload>> TYPES =
                new ConcurrentHashMap<>();

        @Override
        public Type<BufferPayload> type() {
            return TYPES.computeIfAbsent(id, Type::new);
        }
    }

    /** Inbound stream codec for the raw-buffer channel: id + length-prefixed buffer bytes. */
    private static final StreamCodec<RegistryFriendlyByteBuf, BufferPayload> BUFFER_CODEC =
            StreamCodec.of(NetworkManager::encodeBuffer, NetworkManager::decodeBuffer);

    private static void encodeBuffer(RegistryFriendlyByteBuf buf, BufferPayload payload) {
        buf.writeResourceLocation(payload.id());
        buf.writeInt(payload.buffer().readableBytes());
        buf.writeBytes(payload.buffer());
    }

    private static BufferPayload decodeBuffer(RegistryFriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        int length = buf.readInt();
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new BufferPayload(id, new FriendlyByteBuf(Unpooled.wrappedBuffer(bytes)));
    }

    private static final Map<Side, Map<ResourceLocation, NetworkReceiver<RegistryFriendlyByteBuf>>> BUFFER_RECEIVERS =
            new ConcurrentHashMap<>();
    private static final Map<Side, Map<CustomPacketPayload.Type<?>, NetworkReceiver<?>>> PAYLOAD_RECEIVERS =
            new ConcurrentHashMap<>();

    /** Forge payload channel carrying Architectury typed payloads and NetworkChannel messages. */
    private static final ResourceLocation CHANNEL_ID =
            ResourceLocation.fromNamespaceAndPath("architectury", "network");
    private static final Object CHANNEL_LOCK = new Object();
    private static final Set<ResourceLocation> BOUND_PAYLOAD_TYPES = ConcurrentHashMap.newKeySet();
    private static final Set<ResourceLocation> BOUND_BUFFER_TYPES = ConcurrentHashMap.newKeySet();
    private static PayloadConnection<CustomPacketPayload> payloadConnection;

    // ------------------------------------------------------------ registration

    /** Register a raw-buffer receiver for the given side and packet id. */
    public static void registerReceiver(Side side, ResourceLocation id,
                                        NetworkReceiver<RegistryFriendlyByteBuf> receiver) {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(id, "id");
        if (receiver == null) {
            return;
        }
        BUFFER_RECEIVERS.computeIfAbsent(side, k -> new ConcurrentHashMap<>()).put(id, receiver);
        attachBufferInbound();
    }

    /** Register a typed payload receiver for the given side and payload type. */
    public static <T extends CustomPacketPayload> void registerReceiver(Side side,
                                                                         CustomPacketPayload.Type<T> type,
                                                                         StreamCodec<RegistryFriendlyByteBuf, T> codec,
                                                                         NetworkReceiver<T> receiver) {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(type, "type");
        if (receiver != null) {
            PAYLOAD_RECEIVERS.computeIfAbsent(side, k -> new ConcurrentHashMap<>()).put(type, receiver);
        }
        if (codec != null) {
            attachInbound(type, codec, null);
        }
    }

    /** Reserve an S2C payload type id (metadata hook; a codec is still required for inbound decode). */
    public static void registerS2CPayloadType(ResourceLocation id) {
        // No codec is available for a bare id, so nothing can be bound on the payload channel yet.
    }

    /** Register an S2C payload type with its codec on the Architectury payload channel. */
    public static <T extends CustomPacketPayload> void registerS2CPayloadType(
            CustomPacketPayload.Type<T> type, StreamCodec<RegistryFriendlyByteBuf, T> codec) {
        Objects.requireNonNull(type, "type");
        if (codec != null) {
            attachInbound(type, codec, null);
        }
    }

    /**
     * Bind a payload type + codec to the shared {@code architectury:network} Forge payload channel.
     * Inbound payloads are dispatched to {@code explicitReceiver} when supplied, otherwise to the
     * receiver registered for the arrival side (client → S2C, server → C2S).
     */
    static <T extends CustomPacketPayload> void attachInbound(CustomPacketPayload.Type<T> type,
                                                               StreamCodec<RegistryFriendlyByteBuf, T> codec,
                                                               NetworkReceiver<T> explicitReceiver) {
        Objects.requireNonNull(type, "type");
        if (codec == null || !BOUND_PAYLOAD_TYPES.add(type.id())) {
            return;
        }
        synchronized (CHANNEL_LOCK) {
            PayloadConnection<CustomPacketPayload> connection = payloadConnection();
            PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> flow =
                    connection.play().flow(PacketFlow.CLIENTBOUND);
            flow.add(type, codec, (payload, context) -> dispatchPayload(payload, context, explicitReceiver));
            flow.build();
        }
    }

    /**
     * Bind the raw-buffer inbound codec to the shared {@code architectury:network} channel. Registered
     * once: the {@link BufferPayload#CHANNEL_TYPE_ID} entry carries the id + length-prefixed buffer
     * and dispatches to the side's registered raw-buffer receiver.
     */
    private static void attachBufferInbound() {
        if (!BOUND_BUFFER_TYPES.add(BufferPayload.CHANNEL_TYPE_ID)) {
            return;
        }
        synchronized (CHANNEL_LOCK) {
            PayloadConnection<CustomPacketPayload> connection = payloadConnection();
            PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> clientFlow =
                    connection.play().flow(PacketFlow.CLIENTBOUND);
            clientFlow.add(new CustomPacketPayload.Type<>(BufferPayload.CHANNEL_TYPE_ID), BUFFER_CODEC,
                    (payload, context) -> dispatchBuffer((BufferPayload) payload, context));
            PayloadFlow<RegistryFriendlyByteBuf, CustomPacketPayload> serverFlow =
                    connection.play().flow(PacketFlow.SERVERBOUND);
            serverFlow.add(new CustomPacketPayload.Type<>(BufferPayload.CHANNEL_TYPE_ID), BUFFER_CODEC,
                    (payload, context) -> dispatchBuffer((BufferPayload) payload, context));
            clientFlow.build();
            serverFlow.build();
        }
    }

    @SuppressWarnings("unchecked")
    private static void dispatchBuffer(BufferPayload payload, CustomPayloadEvent.Context context) {
        Side side = context != null && context.isClientSide() ? Side.S2C : Side.C2S;
        NetworkReceiver<RegistryFriendlyByteBuf> receiver = receiverFor(side, payload.id());
        if (receiver == null) {
            return;
        }
        ForgePacketContext packetContext = new ForgePacketContext(context);
        FriendlyByteBuf source = payload.buffer();
        byte[] bytes = new byte[source.readableBytes()];
        source.readBytes(bytes);
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(bytes), packetContext.registryAccess());
        receiver.receive(buf, packetContext);
    }

    private static PayloadConnection<CustomPacketPayload> payloadConnection() {
        if (payloadConnection == null) {
            payloadConnection = ChannelBuilder.named(CHANNEL_ID)
                    .networkProtocolVersion(1)
                    .optional()
                    .payloadChannel();
        }
        return payloadConnection;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T extends CustomPacketPayload> void dispatchPayload(T payload,
                                                                         CustomPayloadEvent.Context context,
                                                                         NetworkReceiver<T> explicitReceiver) {
        NetworkReceiver<T> receiver = explicitReceiver;
        if (receiver == null) {
            Side side = context != null && context.isClientSide() ? Side.S2C : Side.C2S;
            receiver = (NetworkReceiver) payloadReceiverFor(side, payload.type());
        }
        if (receiver == null) {
            return;
        }
        receiver.receive(payload, new ForgePacketContext(context));
    }

    /** {@link PacketContext} adapter over the Forge payload event context. */
    private static final class ForgePacketContext implements PacketContext {

        private final CustomPayloadEvent.Context context;

        private ForgePacketContext(CustomPayloadEvent.Context context) {
            this.context = context;
        }

        @Override
        public Player getPlayer() {
            return context == null ? null : context.getSender();
        }

        @Override
        public void queue(Runnable runnable) {
            if (runnable == null) {
                return;
            }
            if (context == null) {
                runnable.run();
                return;
            }
            context.enqueueWork(runnable);
        }

        @Override
        public Env getEnvironment() {
            return context != null && context.isClientSide() ? Env.CLIENT : Env.SERVER;
        }

        @Override
        public RegistryAccess registryAccess() {
            RegistryAccess live = liveRegistryAccess(context);
            return live != null ? live : builtInRegistryAccess();
        }
    }

    /**
     * Resolve the live registry access from the arrival context: the running server on the server
     * side, the loaded client level on the client side. Returns {@code null} when no live game loop
     * is booted (the headless self-test case).
     */
    private static RegistryAccess liveRegistryAccess(CustomPayloadEvent.Context context) {
        if (context != null && context.isServerSide()) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                return server.registryAccess();
            }
        } else if (context != null && context.isClientSide()) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft != null && minecraft.level != null) {
                return minecraft.level.registryAccess();
            }
        }
        return null;
    }

    /** Cached fallback registry access over the built-in registries (no live game loop needed). */
    private static volatile RegistryAccess builtInAccess;

    private static RegistryAccess builtInRegistryAccess() {
        RegistryAccess access = builtInAccess;
        if (access == null) {
            synchronized (NetworkManager.class) {
                access = builtInAccess;
                if (access == null) {
                    access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
                    builtInAccess = access;
                }
            }
        }
        return access;
    }

    // ------------------------------------------------------------ outbound dispatch

    /** Send a raw buffer to one player over the live connection (no-op without a connection). */
    public static void sendToPlayer(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buf) {
        if (player == null || player.connection == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player, new BufferPayload(id, buf));
    }

    /** Send a raw buffer to every listed player. */
    public static void sendToPlayers(Iterable<ServerPlayer> players, ResourceLocation id,
                                     FriendlyByteBuf buf) {
        if (players == null) {
            return;
        }
        for (ServerPlayer player : players) {
            sendToPlayer(player, id, buf);
        }
    }

    /** Send a raw buffer to the server over the live connection (no-op without a connection). */
    public static void sendToServer(ResourceLocation id, FriendlyByteBuf buf) {
        PacketDistributor.sendToServer(new BufferPayload(id, buf));
    }

    /** Send a typed payload to one player over the live connection. */
    public static <T extends CustomPacketPayload> void sendToPlayer(ServerPlayer player, T payload) {
        if (player != null && player.connection != null) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    /** Send a typed payload to every listed player. */
    public static <T extends CustomPacketPayload> void sendToPlayers(Iterable<ServerPlayer> players, T payload) {
        if (players == null) {
            return;
        }
        for (ServerPlayer player : players) {
            sendToPlayer(player, payload);
        }
    }

    /** Send a typed payload to the server over the live connection. */
    public static <T extends CustomPacketPayload> void sendToServer(T payload) {
        PacketDistributor.sendToServer(payload);
    }

    // ------------------------------------------------------------ can-receive

    /** Whether a C2S receiver is registered for the given packet id. */
    public static boolean canServerReceive(ResourceLocation id) {
        return receiverFor(Side.C2S, id) != null;
    }

    /** Whether an S2C receiver is registered for the given packet id. */
    public static boolean canPlayerReceive(ServerPlayer player, ResourceLocation id) {
        return receiverFor(Side.S2C, id) != null;
    }

    /** Whether a C2S receiver is registered for the given payload type. */
    public static boolean canServerReceive(CustomPacketPayload.Type<?> type) {
        return payloadReceiverFor(Side.C2S, type) != null;
    }

    /** Whether an S2C receiver is registered for the given payload type. */
    public static boolean canPlayerReceive(ServerPlayer player, CustomPacketPayload.Type<?> type) {
        return payloadReceiverFor(Side.S2C, type) != null;
    }

    // ------------------------------------------------------------ side helpers

    /** Server -> client side. */
    public static Side s2c() {
        return Side.S2C;
    }

    /** Client -> server side. */
    public static Side c2s() {
        return Side.C2S;
    }

    /** Server -> client side (named overload). */
    public static Side serverToClient() {
        return Side.S2C;
    }

    /** Client -> server side (named overload). */
    public static Side clientToServer() {
        return Side.C2S;
    }

    // ------------------------------------------------------------ packet wrapping

    /** Wrap the raw buffer in the vanilla custom-payload packet for the given side (no send). */
    public static Packet<?> toPacket(Side side, ResourceLocation id, FriendlyByteBuf buf) {
        CustomPacketPayload payload = new BufferPayload(id, buf);
        return side == Side.S2C
                ? new ClientboundCustomPayloadPacket(payload)
                : new ServerboundCustomPayloadPacket(payload);
    }

    /** Single-element packet list wrapper over {@link #toPacket(Side, ResourceLocation, FriendlyByteBuf)}. */
    public static java.util.List<Packet<?>> toPackets(Side side, ResourceLocation id, FriendlyByteBuf buf) {
        return java.util.List.of(toPacket(side, id, buf));
    }

    // ------------------------------------------------------------ internal lookup

    private static NetworkReceiver<RegistryFriendlyByteBuf> receiverFor(Side side, ResourceLocation id) {
        Map<ResourceLocation, NetworkReceiver<RegistryFriendlyByteBuf>> byId = BUFFER_RECEIVERS.get(side);
        return byId == null ? null : byId.get(id);
    }

    private static NetworkReceiver<?> payloadReceiverFor(Side side, CustomPacketPayload.Type<?> type) {
        Map<CustomPacketPayload.Type<?>, NetworkReceiver<?>> byType = PAYLOAD_RECEIVERS.get(side);
        return byType == null ? null : byType.get(type);
    }

    /** Probe/bridge hook: the raw-buffer receiver registered for a side and id, if any. */
    public static NetworkReceiver<RegistryFriendlyByteBuf> bufferReceiver(Side side, ResourceLocation id) {
        return receiverFor(side, id);
    }

    /** Probe/bridge hook: encode a raw buffer packet to the outbound wire buffer (self-test roundtrip). */
    public static RegistryFriendlyByteBuf encodeBufferProbe(ResourceLocation id, FriendlyByteBuf buf) {
        RegistryFriendlyByteBuf out =
                new RegistryFriendlyByteBuf(Unpooled.buffer(), builtInRegistryAccess());
        encodeBuffer(out, new BufferPayload(id, buf));
        return out;
    }

    /** Probe/bridge hook: decode a wire buffer and dispatch to the receiver registered for the side. */
    public static void dispatchBufferProbe(RegistryFriendlyByteBuf wire, CustomPayloadEvent.Context context) {
        dispatchBuffer(decodeBuffer(wire), context);
    }

    /** Probe/bridge hook: the payload receiver registered for a side and type, if any. */
    public static NetworkReceiver<?> payloadReceiver(Side side, CustomPacketPayload.Type<?> type) {
        return payloadReceiverFor(side, type);
    }
}
