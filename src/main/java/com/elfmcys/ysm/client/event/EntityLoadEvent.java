package com.elfmcys.ysm.client.event;

import com.elfmcys.ysm.capability.PlayerAnimatableCapabilityProvider;
import com.elfmcys.ysm.capability.ProjectileAnimatableCapabilityProvider;
import com.elfmcys.ysm.capability.VehicleAnimatableCapabilityProvider;
import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.client.animation.AnimationParallelTicker;
import com.elfmcys.ysm.client.gui.ModelScreen;
import com.elfmcys.ysm.model.service.ClientModelService;
import com.elfmcys.ysm.util.AnimatableCacheUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public class EntityLoadEvent {
    public static void register() {
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> joined(level, entity));
        ClientEntityEvents.ENTITY_UNLOAD.register(EntityLoadEvent::left);
    }

    public static void joined(ClientLevel level, Entity entity) {
        if (level.getEntity(entity.getId()) != entity) {
            return;
        }
        if (entity instanceof LocalPlayer player) {
            EntityCapabilityHolder.get(player, PlayerAnimatableCapabilityProvider.CAP)
                .ifPresent(capability -> capability.joined());
        }
        ClientModelService.current().flatMap(ClientModelService::playerState)
            .ifPresent(owner -> owner.joined(level, entity));
    }

    public static void joinCancelled(ClientLevel level, int entityId) {
        ClientModelService.current().flatMap(ClientModelService::playerState)
            .ifPresent(owner -> owner.joinCancelled(level, entityId));
    }

    private static void left(Entity entity, ClientLevel level) {
        if (entity instanceof LocalPlayer player) {
            RegisterEntityRenderersEvent.releaseFirstPersonArm(player);
        }
        if (entity instanceof Player player) {
            PlayerAnimatableCapabilityProvider.retireExisting(player);
        }
        EntityCapabilityHolder.get(entity, ProjectileAnimatableCapabilityProvider.CAP)
            .ifPresent(capability -> capability.retire());
        EntityCapabilityHolder.get(entity, VehicleAnimatableCapabilityProvider.CAP)
            .ifPresent(capability -> capability.retire());
        ClientModelService.current().flatMap(ClientModelService::playerState)
            .ifPresent(owner -> owner.left(level, entity));
    }

    public static void onClientLevelUnload(ClientLevel level) {
        ClientTrace.endWorld(level);
        ModelScreen.unload(level);
        var player = Minecraft.getInstance().player;
        if (player != null && player.level() == level) {
            RegisterEntityRenderersEvent.releaseFirstPersonArm(player);
        }
        AnimationParallelTicker.retireLevel(level);
        ClientModelService.current().flatMap(ClientModelService::playerState).ifPresent(owner -> owner.unload(level));
        AnimatableCacheUtil.ENTITIES_CACHE.invalidateAll();
    }
}
