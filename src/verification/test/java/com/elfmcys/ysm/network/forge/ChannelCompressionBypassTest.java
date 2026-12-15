package com.elfmcys.ysm.network.fabric;

import com.elfmcys.ysm.network.ClientboundFrame;
import com.elfmcys.ysm.network.NetworkHandler;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.MessageToMessageEncoder;
import java.util.Arrays;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ChannelCompressionBypassTest {
    private static final Identifier YSM_CHANNEL = NetworkHandler.CHANNEL_NAME;

    @Test
    void ysmPacketUsesMinecraftUncompressedEnvelope() {
        var expected = new byte[512];
        Arrays.fill(expected, (byte)3);
        var channel = channel(expected);

        channel.writeOutbound(new ClientboundCustomPayloadPacket(new ClientboundFrame(new byte[0])));
        var encoded = new FriendlyByteBuf(channel.readOutbound());
        try {
            assertNotEquals(0, encoded.readableBytes());
            Assertions.assertEquals(0, encoded.readVarInt());
            var actual = new byte[encoded.readableBytes()];
            encoded.readBytes(actual);
            assertArrayEquals(expected, actual);
        } finally {
            encoded.release();
            channel.finishAndReleaseAll();
        }
    }

    @Test
    void unrelatedPacketStillUsesMinecraftZlib() {
        var channel = channel(new byte[512]);
        channel.writeOutbound(
            new ClientboundCustomPayloadPacket(new TestPayload(Identifier.fromNamespaceAndPath("other", "channel"))));
        ByteBuf output = channel.readOutbound();
        var encoded = new FriendlyByteBuf(output);
        try {
            assertNotEquals(0, encoded.readVarInt());
        } finally {
            encoded.release();
            channel.finishAndReleaseAll();
        }
    }

    private static EmbeddedChannel channel(byte[] payload) {
        return new EmbeddedChannel(new ChannelCompressionBypass.Encoder(1), new TestPacketEncoder(payload),
            new ChannelCompressionBypass.Marker(YSM_CHANNEL));
    }

    private record TestPayload(Identifier id) implements CustomPacketPayload {
        @Override
        public Type<? extends CustomPacketPayload> type() {
            return new Type<>(id);
        }
    }

    private static final class TestPacketEncoder extends MessageToMessageEncoder<ClientboundCustomPayloadPacket> {
        private final byte[] payload;

        private TestPacketEncoder(byte[] payload) {
            this.payload = payload;
        }

        @Override
        protected void encode(ChannelHandlerContext context, ClientboundCustomPayloadPacket message,
            List<Object> output) {
            output.add(io.netty.buffer.Unpooled.wrappedBuffer(payload));
        }
    }
}
