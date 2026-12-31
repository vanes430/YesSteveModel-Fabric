package com.elfmcys.ysm.network.fabric;

import com.elfmcys.ysm.network.protocol.MessageDirection;
import java.util.concurrent.Executor;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Fabric-side packet handling context matching original Forge YsmNetContext API. */
public final class YsmNetContext {
    private final @Nullable MinecraftServer server;
    private final @Nullable ServerPlayer sender;
    private final @Nullable Executor clientExecutor;
    private final Connection connection;

    private YsmNetContext(@Nullable MinecraftServer server, @Nullable ServerPlayer sender,
        @Nullable Executor clientExecutor, Connection connection) {
        this.server = server;
        this.sender = sender;
        this.clientExecutor = clientExecutor;
        this.connection = connection;
    }

    public static YsmNetContext server(MinecraftServer server, ServerPlayer sender) {
        Connection connection =
            ((com.elfmcys.ysm.mixin.ServerCommonPacketListenerAccessor)sender.connection).ysm$getConnection();
        return new YsmNetContext(server, sender, null, connection);
    }

    public static YsmNetContext client(Connection connection, Executor executor) {
        return new YsmNetContext(null, null, executor, connection);
    }

    public @Nullable ServerPlayer sender() {
        return sender;
    }

    public @Nullable ServerPlayer getSender() {
        return sender;
    }

    public Connection connection() {
        return connection;
    }

    public Connection getNetworkManager() {
        return connection;
    }

    public MessageDirection getDirection() {
        return server == null ? MessageDirection.SERVER_TO_CLIENT : MessageDirection.CLIENT_TO_SERVER;
    }

    public void setPacketHandled(boolean handled) {}

    public void enqueueWork(Runnable runnable) {
        if (server != null) {
            server.execute(runnable);
        } else if (clientExecutor != null) {
            clientExecutor.execute(runnable);
        }
    }

    public void disconnect(Component reason) {
        connection.disconnect(reason);
    }
}
