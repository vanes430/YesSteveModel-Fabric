package com.elfmcys.ysm.mixin;

import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.capability.ModelInfoCapability;
import com.elfmcys.ysm.capability.ModelInfoCapabilityProvider;
import com.elfmcys.ysm.network.fabric.ServerPlayerBinding;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerPlayerBindingMixin implements ServerPlayerBinding {
    @Unique
    private long ysm$playerInstanceId;

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("RETURN"))
    private void ysm$playerBindingSent(Packet<?> packet, CallbackInfo ci) {
        if (!((Object)this instanceof ServerGamePacketListenerImpl gameListener)) {
            return;
        }
        if (packet instanceof ClientboundLoginPacket) {
            ysm$playerInstanceId = 1;
        } else if (packet instanceof ClientboundRespawnPacket) {
            if (ysm$playerInstanceId > 0)
                ysm$playerInstanceId = ysm$playerInstanceId == Long.MAX_VALUE ? -1 : ysm$playerInstanceId + 1;
            // A dimension transfer can replace the client player while keeping this server player.
            EntityCapabilityHolder.get(gameListener.player, ModelInfoCapabilityProvider.MODEL_INFO_CAP)
                .ifPresent(ModelInfoCapability::retireProducer);
        }
    }

    @Override
    public long ysm$playerInstanceId() {
        return ysm$playerInstanceId;
    }
}
