package com.elfmcys.ysm.model.service;

import com.elfmcys.ysm.client.demand.ClientDemandCoordinator;
import com.elfmcys.ysm.client.demand.ClientDemandResources;
import com.elfmcys.ysm.config.ClientConfig;
import com.elfmcys.ysm.model.selection.ClientSelectionOwner;
import com.elfmcys.ysm.model.storage.ModelStorageInfra;
import net.minecraft.network.Connection;

/** World- and connection-owned work. All domain operations run on the client owner thread. */
final class ClientSessionScope implements AutoCloseable {
    private final ClientModelService models;
    private final Connection connection;
    private final ClientDemandCoordinator demands;
    private final ClientSelectionOwner selection;
    private Object resourceOwner;
    private boolean closed;

    ClientSessionScope(ClientModelService models, Connection connection, ModelStorageInfra storage) {
        this.models = models;
        this.connection = connection;
        demands = new ClientDemandCoordinator(() -> System.nanoTime() / 1_000_000L, new ClientDemandResources(models),
            () -> ClientConfig.MODEL_SCREEN_EAGER_LOADING.get());
        var selectionHost = new MinecraftSelectionHost(models, connection);
        selection = new ClientSelectionOwner(selectionHost, storage.preferences(),
            () -> System.nanoTime() / 1_000_000L, selectionHost::trace);
    }

    void start(Object owner) {
        resourceOwner = owner;
    }

    boolean matches(Connection candidate) {
        return connection == candidate;
    }

    ClientSelectionOwner selection() {
        return selection;
    }

    ClientDemandCoordinator demands() {
        return demands;
    }

    @Override
    public void close() {
        if (closed)
            return;
        closed = true;
        Throwable failure = ClientModelService.closeOwned(selection, null);
        failure = ClientModelService.closeOwned(demands, failure);
        var owner = resourceOwner;
        resourceOwner = null;
        failure = ClientModelService.closeOwned(() -> models.releaseSessionResources(owner), failure);
        if (failure != null)
            throw ClientModelService.sneakyThrow(failure);
    }
}
