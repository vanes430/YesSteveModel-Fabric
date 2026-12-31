package com.elfmcys.ysm.client.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.capability.PlayerAnimatableCapabilityProvider;
import com.elfmcys.ysm.model.service.ClientModelService;
import com.elfmcys.ysm.client.texture.CustomTextureManager;
import com.elfmcys.ysm.client.gui.overlay.DebugAnimationScreen;
import com.elfmcys.ysm.config.ClientConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

public class ClientTickEvent {
    private static int tickCount;
    private static int refreshRate = 60;

    public static void register() {
        // Original Forge logic ran during Phase.START
        ClientTickEvents.START_CLIENT_TICK.register(client -> onClientTick());
    }

    public static void onClientTick() {
        if (!YesSteveModel.isAvailable()) {
            RegisterEntityRenderersEvent.releaseFirstPersonArm();
            return;
        }
        tickCount++;
        DebugAnimationScreen.retireInvalidTarget();
        CustomTextureManager.tick();
        ClientModelService.current().ifPresent(ClientModelService::tick);
        refreshRate = Minecraft.getInstance().getWindow().getRefreshRate();

        var player = Minecraft.getInstance().player;
        if (player == null || ClientConfig.DISABLE_SELF_MODEL.get() || ClientConfig.DISABLE_SELF_HANDS.get()) {
            RegisterEntityRenderersEvent.releaseFirstPersonArm();
            return;
        }
        var capability = EntityCapabilityHolder.get(player, PlayerAnimatableCapabilityProvider.CAP).orElse(null);
        if (capability == null) {
            RegisterEntityRenderersEvent.releaseFirstPersonArm();
        } else {
            RegisterEntityRenderersEvent.alignFirstPersonArm(capability);
        }
    }

    public static int getTickCount() {
        return tickCount;
    }

    public static int getRefreshRate() {
        return refreshRate;
    }
}
