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

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Architectury named network channel: per-message codec registration and outbound dispatch.
 *
 * <p>Shape follows Architectury 13.x {@code dev.architectury.networking.NetworkChannel}. Messages
 * are registered with an encoder, a decoder and an inbound consumer; sends encode the message and
 * hand the buffer to the {@link NetworkManager}.</p>
 *
 * <p><b>Inbound (round14-A)</b>: {@link #register} also binds each message (packet id, codec,
 * consumer) to the shared Forge-family payload channel, so payloads arriving through the Forge
 * payload bridge are decoded and delivered to the registered consumer with a real
 * {@link NetworkManager.PacketContext}. {@link #dispatchForProbe} remains as the probe-side path.
 * The legacy raw-buffer path ({@code NetworkManager.registerReceiver(Side, ResourceLocation, …)})
 * is still probe-only.</p>
 */
public final class NetworkChannel {

    /** Registered message codec and consumer for one message type. */
    record MessageInfo<T>(ResourceLocation packetId,
                           BiConsumer<T, FriendlyByteBuf> encoder,
                           Function<FriendlyByteBuf, T> decoder,
                           BiConsumer<T, Supplier<NetworkManager.PacketContext>> messageConsumer) {
    }

    private final ResourceLocation id;
    private final Map<Class<?>, MessageInfo<?>> messages = new ConcurrentHashMap<>();

    private NetworkChannel(ResourceLocation id) {
        this.id = id;
    }

    /** Create a channel for the given channel id. */
    public static NetworkChannel create(ResourceLocation id) {
        Objects.requireNonNull(id, "id");
        return new NetworkChannel(id);
    }

    /**
     * Register a message type on this channel.
     *
     * <p>Besides recording the codec, the message is bound to the shared Forge-family payload
     * channel through {@link NetworkManager} (round14-A): an inbound payload carrying this
     * channel's packet id is decoded with {@code decoder} and delivered to
     * {@code messageConsumer} with the arrival context.</p>
     *
     * @param type           message class
     * @param encoder        writes the message into a buffer
     * @param decoder        reads a message back out of a buffer
     * @param messageConsumer inbound consumer: message plus a packet-context supplier
     */
    public <T> void register(Class<T> type,
                             BiConsumer<T, FriendlyByteBuf> encoder,
                             Function<FriendlyByteBuf, T> decoder,
                             BiConsumer<T, Supplier<NetworkManager.PacketContext>> messageConsumer) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(encoder, "encoder");
        Objects.requireNonNull(decoder, "decoder");
        Objects.requireNonNull(messageConsumer, "messageConsumer");
        String packetPath = id.getPath() + "/" + Integer.toHexString(type.getName().hashCode());
        ResourceLocation packetId = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), packetPath);
        MessageInfo<T> info = new MessageInfo<>(packetId, encoder, decoder, messageConsumer);
        messages.put(type, info);
        bindInbound(info);
    }

    /** Bind one registered message to the shared Forge payload channel for real inbound dispatch. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private <T> void bindInbound(MessageInfo<T> info) {
        CustomPacketPayload.Type<MessagePayload> payloadType =
                new CustomPacketPayload.Type<>(info.packetId());
        StreamCodec<RegistryFriendlyByteBuf, MessagePayload> codec =
                new StreamCodec<RegistryFriendlyByteBuf, MessagePayload>() {
                    @Override
                    public MessagePayload decode(RegistryFriendlyByteBuf buf) {
                        return new MessagePayload(payloadType, info.decoder().apply(buf));
                    }

                    @Override
                    public void encode(RegistryFriendlyByteBuf buf, MessagePayload payload) {
                        info.encoder().accept((T) payload.message, buf);
                    }
                };
        NetworkManager.NetworkReceiver<MessagePayload> receiver = (payload, context) -> {
            T message = (T) payload.message;
            info.messageConsumer().accept(message, () -> context);
        };
        NetworkManager.attachInbound(payloadType, codec, receiver);
    }

    /**
     * Probe/bridge hook: wrap a message into the inbound payload object carried by the Forge
     * payload channel (used by the self-test to feed {@code ForgePayloadBridge.handle}).
     *
     * @return the payload, or {@code null} when the message class is not registered
     */
    @SuppressWarnings("unchecked")
    public <T> CustomPacketPayload toPayload(T message) {
        if (message == null) {
            return null;
        }
        MessageInfo<T> info = (MessageInfo<T>) messages.get(message.getClass());
        if (info == null) {
            return null;
        }
        return new MessagePayload(new CustomPacketPayload.Type<>(info.packetId()), message);
    }

    /** Inbound payload wrapper for one {@link NetworkChannel} message. */
    private static final class MessagePayload implements CustomPacketPayload {

        private final Type<MessagePayload> type;
        private final Object message;

        private MessagePayload(Type<MessagePayload> type, Object message) {
            this.type = type;
            this.message = message;
        }

        @Override
        public Type<MessagePayload> type() {
            return type;
        }
    }

    /** Wrap the message in the vanilla packet for the given side (no send). */
    public <T> Packet<?> toPacket(NetworkManager.Side side, T message, RegistryAccess registryAccess) {
        MessageInfo<T> info = info(message.getClass());
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        info.encoder().accept(message, buf);
        return NetworkManager.toPacket(side, info.packetId(), buf);
    }

    /** Encode and send the message to one player over the live connection. */
    public <T> void sendToPlayer(ServerPlayer player, T message) {
        MessageInfo<T> info = info(message.getClass());
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        info.encoder().accept(message, buf);
        NetworkManager.sendToPlayer(player, info.packetId(), buf);
    }

    /** Encode and send the message to every listed player. */
    public <T> void sendToPlayers(Iterable<ServerPlayer> players, T message) {
        MessageInfo<T> info = info(message.getClass());
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        info.encoder().accept(message, buf);
        NetworkManager.sendToPlayers(players, info.packetId(), buf);
    }

    /** Encode and send the message to the server over the live connection. */
    public <T> void sendToServer(T message) {
        MessageInfo<T> info = info(message.getClass());
        FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        info.encoder().accept(message, buf);
        NetworkManager.sendToServer(info.packetId(), buf);
    }

    /** Whether a C2S receiver is registered for the message type. */
    public <T> boolean canServerReceive(Class<T> type) {
        MessageInfo<T> info = info(type);
        return info != null && NetworkManager.canServerReceive(info.packetId());
    }

    /** Whether an S2C receiver is registered for the message type. */
    public <T> boolean canPlayerReceive(ServerPlayer player, Class<T> type) {
        MessageInfo<T> info = info(type);
        return info != null && NetworkManager.canPlayerReceive(player, info.packetId());
    }

    /** Stable string hash used by Architectury's packet id derivation. */
    public static long hashCodeString(String value) {
        return value == null ? 0L : value.hashCode();
    }

    @SuppressWarnings("unchecked")
    private <T> MessageInfo<T> info(Class<?> type) {
        return (MessageInfo<T>) messages.get(type);
    }

    /**
     * Probe/bridge hook: decode and dispatch one inbound buffer to the registered consumers.
     * The caller supplies the packet context; real-connection inbound routing is a listed residual.
     */
    @SuppressWarnings("unchecked")
    public <T> void dispatchForProbe(RegistryFriendlyByteBuf buf,
                                      Supplier<NetworkManager.PacketContext> contextSupplier) {
        for (MessageInfo<?> raw : messages.values()) {
            MessageInfo<T> info = (MessageInfo<T>) raw;
            T message = info.decoder().apply(buf);
            info.messageConsumer().accept(message, contextSupplier);
        }
    }
}
