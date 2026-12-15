package com.elfmcys.ysm.mixin;

import com.elfmcys.ysm.network.fabric.YsmConnectionData;
import net.minecraft.network.Connection;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.concurrent.ConcurrentHashMap;

@Mixin(Connection.class)
public abstract class ConnectionAttributeMixin implements YsmConnectionData {
    @Unique
    private final ConcurrentHashMap<String, Object> ysm$attributes = new ConcurrentHashMap<>();

    @Unique
    private Channel ysm$channel;

    @Inject(method = "channelActive", at = @At("HEAD"))
    private void ysm$captureChannel(ChannelHandlerContext context, CallbackInfo ci) {
        ysm$channel = context.channel();
    }

    @Override
    public ConcurrentHashMap<String, Object> ysm$attributes() {
        return ysm$attributes;
    }

    @Override
    public Channel ysm$channel() {
        return ysm$channel;
    }
}
