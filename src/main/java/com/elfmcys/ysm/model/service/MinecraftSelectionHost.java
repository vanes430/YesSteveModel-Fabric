package com.elfmcys.ysm.model.service;

import com.elfmcys.ysm.capability.fabric.EntityCapabilityHolder;
import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.capability.AuthModelsCapabilityProvider;
import com.elfmcys.ysm.capability.PlayerAnimatableCapability;
import com.elfmcys.ysm.capability.PlayerAnimatableCapabilityProvider;
import com.elfmcys.ysm.client.ClientTrace;
import com.elfmcys.ysm.client.gui.overlay.DebugAnimationScreen;
import com.elfmcys.ysm.diagnostics.TraceContext;
import com.elfmcys.ysm.model.catalog.content.ManagedContainer;
import com.elfmcys.ysm.model.domain.PublishedModelId;
import com.elfmcys.ysm.model.domain.RenderTargetIds;
import com.elfmcys.ysm.model.catalog.snapshot.CatalogSnapshot;
import com.elfmcys.ysm.model.resource.client.ModelResourcePurpose;
import com.elfmcys.ysm.model.selection.ClientSelectionOwner;
import com.elfmcys.ysm.model.selection.SelectionTarget;
import com.elfmcys.ysm.model.storage.PlayerPreferences;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;

final class MinecraftSelectionHost implements ClientSelectionOwner.Host {
    private final ClientModelService models;
    private final Connection connection;
    private final Object authority = new Object();

    MinecraftSelectionHost(ClientModelService models, Connection connection) {
        this.models = models;
        this.connection = connection;
    }

    public Object authority() {
        return authority;
    }

    public boolean canSwitchModel() {
        return true;
    }

    public CatalogSnapshot localCatalog() {
        return models.catalog().catalog();
    }

    public UUID account() {
        var player = localPlayer();
        return player == null ? null : player.getUUID();
    }

    public PlayerAnimatableCapability player() {
        var local = localPlayer();
        if (local == null || local.level().getEntity(local.getId()) != local)
            return null;
        var capability = EntityCapabilityHolder.peek(local, PlayerAnimatableCapabilityProvider.CAP);
        if (capability != null && capability.isRetired()) {
            // The LocalPlayer can survive the level unload that retired its capability and re-enter
            // without an entity-load event; renew it instead of selecting a model on a retired entity.
            EntityCapabilityHolder.evict(local, PlayerAnimatableCapabilityProvider.CAP);
            capability = null;
        }
        if (capability == null) {
            var created = EntityCapabilityHolder.get(local, PlayerAnimatableCapabilityProvider.CAP).orElse(null);
            if (created != null)
                created.joined();
            return created;
        }
        return capability;
    }

    TraceContext trace() {
        var player = player();
        return player == null ? ClientTrace.context() : player.traceContext();
    }

    private LocalPlayer localPlayer() {
        var minecraft = Minecraft.getInstance();
        var player = minecraft == null ? null : minecraft.player;
        return player != null && minecraft.level != null && player.connection != null
            && player.connection.getConnection() == connection ? player : null;
    }

    public Object member(SelectionTarget target) {
        if (target.identity().isIntrinsicDefault())
            return PublishedModelId.INTRINSIC_DEFAULT;
        var entry = models.catalog().find(target.modelId()).orElse(null);
        if (entry == null)
            return null;
        if (entry.authorizationRequired()) {
            var player = localPlayer();
            if (player == null || !EntityCapabilityHolder.get(player, AuthModelsCapabilityProvider.AUTH_MODELS_CAP)
                .map(auth -> auth.containModel(target.modelId())).orElse(false))
                return null;
        }
        return models.catalogProjection().member(target.modelId());
    }

    public List<String> fields(SelectionTarget target) {
        if (target.identity().isIntrinsicDefault())
            return models.defaultAnimations().defaultSelfPlayerMain();
        var entry = models.catalog().find(target.modelId()).orElse(null);
        if (entry == null)
            return null;
        var descriptor = entry.displayRepresentation().view().getRenderTarget(RenderTargetIds.PLAYER);
        if (descriptor == null
            || !target.texture().isEmpty() && !descriptor.getTextureNames().contains(target.texture()))
            throw new IllegalArgumentException("Selected player target or texture is missing");
        return models.defaultAnimations().effectiveMain(target.identity(), descriptor);
    }

    public boolean fullReady(SelectionTarget target) {
        var request = models.resourceRequest(target.identity(), RenderTargetIds.PLAYER, target.texture(),
            ModelResourcePurpose.FULL, AbstractClientPlayer.class);
        return models.hasExactReady(request);
    }

    @Override
    public boolean localContent(SelectionTarget target) {
        var record = models.catalog().catalog().byModelId().get(target.modelId());
        return record != null && record.binding().content() instanceof ManagedContainer;
    }

    public PlayerPreferences.LocalSelection localFallback() {
        var target = models.defaultRenderTarget();
        return new PlayerPreferences.LocalSelection(PublishedModelId.model(target.modelHash()),
            target.info().getSettings().defaultTexture().orElse(""));
    }

    public void failure(ClientSelectionOwner.FailureStage stage, Throwable cause) {
        if (stage != ClientSelectionOwner.FailureStage.INSTALLATION)
            YesSteveModel.LOGGER.warn("Model selection failed during {}", stage, cause);
        message("message.yes_steve_model.selection.failure." + stage.name().toLowerCase(Locale.ROOT));
    }

    public void readFailure(Throwable failure) {
        YesSteveModel.LOGGER.debug("Player preference read failed", failure);
        if (DebugAnimationScreen.isEnabled())
            message("message.yes_steve_model.preferences.failure");
    }

    public void writeFailure(Throwable failure) {
        YesSteveModel.LOGGER.warn("Player preference operation failed", failure);
        message("message.yes_steve_model.preferences.failure");
    }

    public void clearCompleted(boolean saved) {
        message(saved ? "message.yes_steve_model.preferences.clear.saved"
            : "message.yes_steve_model.preferences.clear.failed");
    }

    private void message(String key) {
        var player = localPlayer();
        if (player != null)
            player.sendSystemMessage(Component.translatable(key));
    }
}
