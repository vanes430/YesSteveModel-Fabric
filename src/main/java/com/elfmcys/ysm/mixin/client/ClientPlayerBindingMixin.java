package com.elfmcys.ysm.mixin.client;

import com.elfmcys.ysm.network.fabric.ClientNetworkIngress;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPlayerBindingMixin {
    @Inject(method = {"handleLogin", "handleRespawn"}, at = @At("HEAD"))
    private void ysm$awaitPlayerBinding(CallbackInfo ci) {
        ClientPacketListener listener = (ClientPacketListener)(Object)this;
        if (!Minecraft.getInstance().isSameThread())
            ClientNetworkIngress.awaitPlayerBinding(listener.getConnection());
    }

    @Inject(method = {"handleLogin", "handleRespawn"}, at = @At("RETURN"))
    private void ysm$applyPlayerBinding(CallbackInfo ci) {
        ClientPacketListener listener = (ClientPacketListener)(Object)this;
        ClientNetworkIngress.applyPlayerBinding(listener.getConnection(), Minecraft.getInstance().player);
    }
}
