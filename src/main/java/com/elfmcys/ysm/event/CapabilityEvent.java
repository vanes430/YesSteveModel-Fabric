package com.elfmcys.ysm.event;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.capability.AuthModelsCapability;
import com.elfmcys.ysm.capability.AuthModelsCapabilityProvider;
import com.elfmcys.ysm.capability.EntityModelInfoCapability;
import com.elfmcys.ysm.capability.ModelInfoCapability;
import com.elfmcys.ysm.capability.ModelInfoCapabilityProvider;
import com.elfmcys.ysm.capability.ProjectileModelInfoCapabilityProvider;
import com.elfmcys.ysm.capability.VehicleModelInfoCapabilityProvider;
import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.config.ServerConfig;
import com.elfmcys.ysm.model.ModelRuntime;
import com.elfmcys.ysm.model.domain.CatalogLocation;
import com.elfmcys.ysm.model.domain.PublishedModelId;
import com.elfmcys.ysm.model.service.ServerModelService;
import com.elfmcys.ysm.network.NetworkHandler;
import com.elfmcys.ysm.network.fabric.PlayerStateHandler;
import com.elfmcys.ysm.network.fabric.SessionProtocolHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.Optional;

public final class CapabilityEvent {
    private CapabilityEvent() {}

    public static void register() {
        ServerPlayerEvents.COPY_FROM.register(CapabilityEvent::onPlayerCloned);
        EntityTrackingEvents.START_TRACKING.register(CapabilityEvent::onStartTracking);
        EntityTrackingEvents.STOP_TRACKING.register(CapabilityEvent::onStopTracking);
        ServerEntityEvents.ENTITY_LOAD.register(CapabilityEvent::onEntityJoinWorld);
        ServerTickEvents.END_SERVER_TICK.register(CapabilityEvent::onServerTick);
    }

    private static void onPlayerCloned(ServerPlayer original, ServerPlayer clone, boolean alive) {
        if (!YesSteveModel.isAvailable()) {
            return;
        }
        var model = EntityCapabilityHolder.peek(original, ModelInfoCapabilityProvider.MODEL_INFO_CAP);
        if (model != null) {
            getModelInfoCap(clone).ifPresent(target -> target.moveFrom(model));
        }
        var auth = EntityCapabilityHolder.peek(original, AuthModelsCapabilityProvider.AUTH_MODELS_CAP);
        if (auth != null) {
            getAuthModelsCap(clone).ifPresent(target -> target.copyFrom(auth));
        }
    }

    private static void onStartTracking(Entity tracked, ServerPlayer observer) {
        if (YesSteveModel.isAvailable() && tracked instanceof ServerPlayer subject) {
            ServerModelService.current().ifPresent(service -> service.startPlayerTracking(subject, observer));
        }
    }

    private static void onStopTracking(Entity tracked, ServerPlayer observer) {
        if (YesSteveModel.isAvailable()) {
            ServerModelService.current().ifPresent(service -> service.stopModelTracking(tracked, observer));
        }
    }

    private static void onEntityJoinWorld(Entity entity, ServerLevel level) {
        if (!YesSteveModel.isAvailable() || !(entity instanceof ServerPlayer serverPlayer)) {
            return;
        }
        getModelInfoCap(serverPlayer).ifPresent(modelInfoCap -> {
            if (!NetworkHandler.isPlayerChannelPresent(serverPlayer) && !modelInfoCap.isMandatory()) {
                modelInfoCap.consumeDirty();
                return;
            }
            modelInfoCap.stopAnimation(serverPlayer);
            PlayerStateHandler.sendEntityInitial(serverPlayer);
            PlayerStateHandler.sendFlags(serverPlayer, serverPlayer);
        });
    }

    public static void onServerEntityTick(Entity entity) {
        if (!YesSteveModel.isAvailable()) {
            return;
        }
        if (entity instanceof ServerPlayer player) {
            SessionProtocolHandler.onPlayerEntityTick(player);
            return;
        }
        var capability = EntityModelInfoCapability.find(entity);
        if (capability == null || !(capability.getOwnerModelId() instanceof PublishedModelId.Model)) {
            return;
        }
        ServerModelService.current().ifPresent(service -> {
            if (capability.recover(service.catalog().orElseThrow().catalog())) {
                service.broadcastEntityModel(entity);
            }
        });
    }

    private static void onServerTick(MinecraftServer server) {
        if (!YesSteveModel.isAvailable()) {
            return;
        }
        var lowBandwidthUsage = ServerConfig.LOW_BANDWIDTH_USAGE.get();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            getModelInfoCap(player).ifPresent(cap -> {
                if (!NetworkHandler.isPlayerChannelPresent(player) && !cap.isMandatory()) {
                    cap.consumeDirty();
                    return;
                }
                if (cap.consumeDirty()) {
                    PlayerStateHandler.publishSelection(player);
                }
                if (cap.consumeFlagsDirty()) {
                    PlayerStateHandler.broadcastFlags(player);
                }
                cap.getPropertiesTracker().tick(player, true, lowBandwidthUsage);
            });
        }
        ServerModelService.current().ifPresent(service -> {
            if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
                var system = ModelRuntime.system();
                system.tickCatalog();
                system.tickStorage();
                system.tickServerRuntime();
            }
            service.tick();
        });
    }

    public static void onProjectileSetOwner(Projectile projectile, ServerPlayer owner) {
        EntityCapabilityHolder.get(projectile, ProjectileModelInfoCapabilityProvider.CAP)
            .ifPresent(capability -> assignEntityModel(projectile, owner, capability));
    }

    public static void onVehicleSetModel(Entity vehicle, ServerPlayer owner) {
        EntityCapabilityHolder.get(vehicle, VehicleModelInfoCapabilityProvider.CAP)
            .ifPresent(capability -> assignEntityModel(vehicle, owner, capability));
    }

    private static void assignEntityModel(Entity entity, ServerPlayer owner, EntityModelInfoCapability capability) {
        var service = ServerModelService.current().orElse(null);
        var source = getModelInfoCap(owner).orElse(null);
        if (service == null || source == null || source.selection() == null
            || !NetworkHandler.isPlayerChannelPresent(owner) && !source.isMandatory()) {
            return;
        }
        var model = source.getModelId();
        CatalogLocation location = null;
        if (model instanceof PublishedModelId.Model ordinary) {
            var record = service.catalog().orElseThrow().catalog().byModelId().get(ordinary.hash());
            location = record == null ? source.selectionLocation() : record.location();
        }
        if (capability.assign(model, location, source.getMolangVars().orElseThrow())) {
            service.broadcastEntityModel(entity);
        }
    }

    private static Optional<ModelInfoCapability> getModelInfoCap(Player player) {
        return EntityCapabilityHolder.get(player, ModelInfoCapabilityProvider.MODEL_INFO_CAP);
    }

    private static Optional<AuthModelsCapability> getAuthModelsCap(Player player) {
        return EntityCapabilityHolder.get(player, AuthModelsCapabilityProvider.AUTH_MODELS_CAP);
    }
}
