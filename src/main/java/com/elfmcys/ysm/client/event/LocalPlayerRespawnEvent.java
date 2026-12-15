package com.elfmcys.ysm.client.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.capability.PlayerAnimatableCapabilityProvider;
import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.client.ClientTrace;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;

public class LocalPlayerRespawnEvent {
    public static void onClone(LocalPlayer oldPlayer, LocalPlayer newPlayer) {
        if (!YesSteveModel.isAvailable()) {
            return;
        }
        if (oldPlayer.level() instanceof ClientLevel oldLevel) {
            EntityLoadEvent.onClientLevelUnload(oldLevel);
        }
        if (newPlayer.level() instanceof ClientLevel newLevel) {
            ClientTrace.beginWorld(newLevel);
        }
        var previous = EntityCapabilityHolder.peek(oldPlayer, PlayerAnimatableCapabilityProvider.CAP);
        if (previous != null) {
            previous.waitForAsyncUpdate();
            EntityCapabilityHolder.get(newPlayer, PlayerAnimatableCapabilityProvider.CAP)
                .ifPresent(next -> next.setDisabled(previous.isDisabled()));
        }
    }
}
