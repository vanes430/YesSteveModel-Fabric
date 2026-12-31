package com.elfmcys.ysm.model;

import com.elfmcys.ysm.AssetDirectoryPlatform;
import com.elfmcys.ysm.AssetPaths;
import com.elfmcys.ysm.ProcessAssetPaths;
import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.diagnostics.RuntimeTrace;
import com.elfmcys.ysm.diagnostics.StorageTrace;
import net.fabricmc.loader.api.FabricLoader;

/** Owns the process-wide model system and its fixed asset directories. */
public final class ModelRuntime {
    private static ModelSystem system;
    private static final ProcessAssetPaths directories = new ProcessAssetPaths(ModelRuntime::discoverDirectories);

    private ModelRuntime() {}

    public static synchronized void initialize() {
        if (system != null) {
            return;
        }
        try (var ignored = StorageTrace.use(RuntimeTrace.startup().context())) {
            system = ModelSystem.openDefault(directories.get());
        }
    }

    public static synchronized ModelSystem system() {
        if (system == null) {
            throw new IllegalStateException("Model runtime has not been initialized");
        }
        return system;
    }

    public static AssetPaths paths() {
        return directories.get();
    }

    private static AssetPaths discoverDirectories() {
        var loader = FabricLoader.getInstance();
        var mod = loader.getModContainer(YesSteveModel.MOD_ID).orElseThrow();
        var builtin = mod.findPath("assets/ysm/builtin")
            .or(() -> loader.getModContainer("ysm_assets").flatMap(m -> m.findPath("assets/ysm/builtin")))
            .orElseThrow(() -> new IllegalStateException(
                "Missing assets/ysm/builtin! Install ysm-assets-<hash>.jar alongside ysm-update.jar, or use ysm-full.jar."));
        var environment = java.util.Map.copyOf(System.getenv());
        AssetDirectoryPlatform.MacDirectories mac = null;
        var platform = environment.containsKey("YSM_HOME") ? AssetDirectoryPlatform.Kind.UNSUPPORTED
            : AssetDirectoryPlatform.current();
        if (!environment.containsKey("YSM_HOME") && platform == AssetDirectoryPlatform.Kind.MACOS) {
            try {
                mac = AssetDirectoryPlatform.queryMacDirectories();
            } catch (RuntimeException | LinkageError error) {
                YesSteveModel.LOGGER.error("Global model directory query failed", error);
            }
        }
        var paths =
            AssetPaths.discover(loader.getGameDir(), loader.getConfigDir(), builtin, environment, platform, mac);
        for (var diagnostic : paths.diagnostics()) {
            YesSteveModel.LOGGER.error("Global model directory {} failed at {}: {}", diagnostic.operation(),
                diagnostic.path(), diagnostic.message());
        }
        return paths;
    }
}
