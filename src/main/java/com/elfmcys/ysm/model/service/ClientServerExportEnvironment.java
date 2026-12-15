package com.elfmcys.ysm.model.service;

import com.elfmcys.ysm.diagnostics.TraceContext;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.server.MinecraftServer;

@Environment(EnvType.CLIENT)
public final class ClientServerExportEnvironment {
    private ClientServerExportEnvironment() {}

    public static ModelExportService.Environment create(MinecraftServer server,
        Supplier<com.elfmcys.ysm.model.catalog.snapshot.ServerCatalog> catalog, TraceContext trace) {
        return ClientModelService.createExportEnvironment(server, catalog, trace);
    }
}
