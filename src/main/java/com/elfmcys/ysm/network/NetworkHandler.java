package com.elfmcys.ysm.network;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.buffer.ArrayBuffer;
import com.elfmcys.ysm.buffer.UniBuffer;
import com.elfmcys.ysm.diagnostics.RuntimeTrace;
import com.elfmcys.ysm.diagnostics.TraceContext;
import com.elfmcys.ysm.model.service.ServerModelService;
import com.elfmcys.ysm.network.NetworkTrace.Frame;
import com.elfmcys.ysm.network.fabric.ClientConnectionProtocol;
import com.elfmcys.ysm.network.fabric.ClientNetworkIngress;
import com.elfmcys.ysm.network.fabric.ForgeUniBufferIO;
import com.elfmcys.ysm.network.fabric.YsmConnectionData;
import com.elfmcys.ysm.network.fabric.YsmNetContext;
import com.elfmcys.ysm.network.frame.FrameCodec;
import com.elfmcys.ysm.network.frame.OutboundFrame;
import com.elfmcys.ysm.network.protocol.MessageDirection;
import com.elfmcys.ysm.network.protocol.ProtocolMessageSpec;
import com.elfmcys.ysm.network.protocol.ProtocolMessages;
import com.elfmcys.ysm.network.protocol.ProtocolVersion;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import us.hebi.quickbuf.ProtoMessage;

import java.util.UUID;
import java.util.function.Consumer;

public final class NetworkHandler {
    public static final String VERSION = ProtocolVersion.TRANSPORT_VERSION;
    public static final Identifier CHANNEL_NAME =
        Identifier.fromNamespaceAndPath(YesSteveModel.MOD_ID, ProtocolVersion.CHANNEL_PATH);
    private static final String SERVER_TRACE = "ysm:server_trace";

    private NetworkHandler() {}

    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(ServerboundFrame.TYPE, ServerboundFrame.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ClientboundFrame.TYPE, ClientboundFrame.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ServerboundFrame.TYPE, (payload, context) -> receive(payload.data(),
            YsmNetContext.server(context.server(), context.player()), MessageDirection.CLIENT_TO_SERVER));
    }

    public static void initClient() {
        ClientPlayNetworking.registerGlobalReceiver(ClientboundFrame.TYPE,
            (payload, context) -> receive(payload.data(),
                com.elfmcys.ysm.network.fabric.ClientYsmNetContext.create(context.client()),
                MessageDirection.SERVER_TO_CLIENT));
    }

    public static boolean isPlayerChannelPresent(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, ClientboundFrame.TYPE);
    }

    public static boolean isRemoteChannelPresent() {
        return ClientPlayNetworking.canSend(ServerboundFrame.TYPE);
    }

    public static boolean isChannelPresent(@Nullable Connection connection) {
        return connection != null && connection.isConnected();
    }

    public static int sendToServer(Connection connection, NetworkPayload<?> payload) {
        return sendToServer(connection, payload, RuntimeTrace.client().context());
    }

    public static int sendToServer(Connection connection, NetworkPayload<?> payload, @Nullable TraceContext trace) {
        try (payload; var protobuf = ProtocolBuffer.serialize(payload.protobuf());
            var empty = ArrayBuffer.allocate(0)) {
            var raw = payload.raw().<UniBuffer>map(value -> value).orElse(empty);
            var spec = messageSpec(payload.protobuf(), MessageDirection.CLIENT_TO_SERVER);
            spec.attachmentPolicy().validate(raw.size());
            try (var frame = FrameCodec.encode(spec.id(), protobuf, raw)) {
                sendFrame(MessageDirection.CLIENT_TO_SERVER, connection::send, frame, trace, spec.id(), null);
                return frame.size();
            }
        }
    }

    public static void sendToServer(Connection connection, ProtoMessage<?> message) {
        sendToServer(connection, payload(message));
    }

    public static void sendToServer(Connection connection, ProtoMessage<?> message, @Nullable TraceContext trace) {
        sendToServer(connection, payload(message), trace);
    }

    public static void sendToServer(ProtoMessage<?> message) {
        sendToServer(payload(message));
    }

    public static void sendToServer(NetworkPayload<?> payload) {
        ClientPacketListener listener = Minecraft.getInstance().getConnection();
        var connection = listener == null ? null : listener.getConnection();
        var trace = RuntimeTrace.client().context();
        if (!isRemoteChannelPresent() || connection == null) {
            try (payload) {
                NetworkTrace.dropped(trace, MessageDirection.CLIENT_TO_SERVER, payload.protobuf(),
                    "channel-unavailable");
            }
            return;
        }
        sendToServer(connection, payload, trace);
    }

    public static void sendToClientPlayer(ProtoMessage<?> message, Player player) {
        sendToClientPlayer(payload(message), player);
    }

    public static void sendToClientPlayer(NetworkPayload<?> payload, Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            payload.close();
            return;
        }
        var trace = serverTrace(connection(serverPlayer), serverPlayer);
        sendToPlayers(java.util.List.of(serverPlayer), payload, trace);
    }

    public static void broadcastToVisiblePlayers(ProtoMessage<?> message, Entity centerEntity) {
        sendToPlayers(PlayerLookup.tracking(centerEntity), payload(message),
            ServerModelService.networkTrace(centerEntity.level().getServer()));
    }

    public static void broadcastToVisiblePlayersAndSelf(ProtoMessage<?> message, Entity centerEntity) {
        var players = new java.util.ArrayList<>(PlayerLookup.tracking(centerEntity));
        if (centerEntity instanceof ServerPlayer self && !players.contains(self)) {
            players.add(self);
        }
        sendToPlayers(players, payload(message), ServerModelService.networkTrace(centerEntity.level().getServer()));
    }

    private static void sendToPlayers(Iterable<ServerPlayer> players, NetworkPayload<?> payload,
        @Nullable TraceContext trace) {
        try (payload; var protobuf = ProtocolBuffer.serialize(payload.protobuf());
            var empty = ArrayBuffer.allocate(0)) {
            var attachment = payload.raw().<UniBuffer>map(value -> value).orElse(empty);
            var spec = messageSpec(payload.protobuf(), MessageDirection.SERVER_TO_CLIENT);
            spec.attachmentPolicy().validate(attachment.size());
            try (var frame = FrameCodec.encode(spec.id(), protobuf, attachment)) {
                for (ServerPlayer player : players) {
                    sendFrame(MessageDirection.SERVER_TO_CLIENT, connection(player)::send, frame, trace, spec.id(),
                        player.getUUID());
                }
            }
        }
    }

    public static void sendFrameToClient(Connection connection, OutboundFrame frame) {
        sendFrame(MessageDirection.SERVER_TO_CLIENT, connection::send, frame, null, NetworkTrace.UNKNOWN, null);
    }

    private static void sendFrame(MessageDirection direction, Consumer<Packet<?>> sender, OutboundFrame frame,
        @Nullable TraceContext trace, int messageId, @Nullable UUID peer) {
        NetworkTrace.frame(trace, direction, messageId, Frame.ATTEMPT, peer);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer(frame.size(), frame.size()));
        var submitted = false;
        try {
            ForgeUniBufferIO.write(buffer, frame.borrow());
            byte[] data = ByteBufUtil.getBytes(buffer, 0, buffer.readableBytes(), false);
            Packet<?> packet = direction == MessageDirection.CLIENT_TO_SERVER
                ? new ServerboundCustomPayloadPacket(new ServerboundFrame(data))
                : new ClientboundCustomPayloadPacket(new ClientboundFrame(data));
            sender.accept(packet);
            submitted = true;
            NetworkTrace.submitted(trace, direction, messageId, frame.size(), peer);
        } finally {
            buffer.release();
            if (!submitted) {
                NetworkTrace.frame(trace, direction, messageId, Frame.SEND_FAILED, peer);
            }
        }
    }

    private static ProtocolMessageSpec<?> messageSpec(ProtoMessage<?> message, MessageDirection direction) {
        var spec = ProtocolMessages.REGISTRY.find(message.getClass()).orElseThrow(
            () -> new IllegalArgumentException("Unregistered protocol message type: " + message.getClass().getName()));
        if (!spec.direction().accepts(direction)) {
            throw new IllegalArgumentException("Protocol message has the wrong network direction");
        }
        return spec;
    }

    private static void receive(byte[] data, YsmNetContext source, MessageDirection direction) {
        var trace = receiveTrace(source);
        var peer =
            direction == MessageDirection.CLIENT_TO_SERVER && NetworkTrace.enabled(trace) ? serverPeer(source) : null;
        var packet = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        var frameBytes = packet.readableBytes();
        var start = packet.readerIndex();
        observeReceive(trace, direction, packet, start, frameBytes, Frame.RECEIVED, peer);
        try {
            var wire = com.elfmcys.ysm.buffer.SharedNativeBuffer.adopt(ForgeUniBufferIO.readNative(packet, frameBytes));
            try (var frame = FrameCodec.decode(wire, id -> ProtocolInbound.accepts(id, direction))) {
                var spec = ProtocolMessages.REGISTRY.find(frame.messageId()).orElseThrow();
                ProtocolInbound.dispatch(frame, spec, () -> source, trace, direction, peer);
            }
        } catch (RuntimeException error) {
            observeReceive(trace, direction, packet, start, frameBytes, Frame.DROPPED, peer);
            YesSteveModel.LOGGER.warn("Rejected invalid YSM frame", error);
            if (direction == MessageDirection.SERVER_TO_CLIENT) {
                ClientNetworkIngress.submit(source.connection(), ClientConnectionProtocol::failProtocolSession);
            }
        } finally {
            packet.release();
        }
    }

    private static void observeReceive(@Nullable TraceContext trace, MessageDirection direction, FriendlyByteBuf packet,
        int start, int frameBytes, Frame stage, @Nullable UUID peer) {
        if (NetworkTrace.enabled(trace)) {
            var id = frameBytes == 0 ? NetworkTrace.UNKNOWN : packet.getUnsignedByte(start) >>> 1;
            NetworkTrace.frame(trace, direction, id, stage, peer);
        }
    }

    public static @Nullable TraceContext receiveTrace(YsmNetContext source) {
        return source.getDirection() == MessageDirection.SERVER_TO_CLIENT ? RuntimeTrace.client().context()
            : serverTrace(source.connection(), source.sender());
    }

    public static void bindServerTrace(Connection connection, TraceContext trace, UUID peer) {
        if (connection instanceof YsmConnectionData data) {
            data.ysm$attributes().putIfAbsent(SERVER_TRACE, new ServerTrace(trace, peer));
        }
    }

    public static @Nullable UUID serverPeer(YsmNetContext source) {
        if (source.sender() != null) {
            return source.sender().getUUID();
        }
        var bound = boundServerTrace(source.connection());
        return bound == null ? null : bound.peer;
    }

    private static @Nullable ServerTrace boundServerTrace(Connection connection) {
        return connection instanceof YsmConnectionData data
            && data.ysm$attributes().get(SERVER_TRACE) instanceof ServerTrace trace ? trace : null;
    }

    private static @Nullable TraceContext serverTrace(Connection connection, @Nullable ServerPlayer sender) {
        var bound = boundServerTrace(connection);
        if (bound != null) {
            return bound.trace;
        }
        return sender == null ? null : ServerModelService.networkTrace(sender.level().getServer());
    }

    private static Connection connection(ServerPlayer player) {
        return ((com.elfmcys.ysm.mixin.ServerCommonPacketListenerAccessor)player.connection).ysm$getConnection();
    }

    private record ServerTrace(TraceContext trace, UUID peer) {
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static NetworkPayload<?> payload(ProtoMessage<?> message) {
        return NetworkPayload.protobuf((ProtoMessage)message);
    }
}
