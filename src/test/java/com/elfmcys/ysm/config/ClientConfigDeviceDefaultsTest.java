package com.elfmcys.ysm.config;

import com.elfmcys.ysm.config.spec.YsmConfigSpec;
import com.elfmcys.ysm.natives.NativeRuntime;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientConfigDeviceDefaultsTest {
    @TempDir
    Path directory;

    @ParameterizedTest
    @EnumSource(NativeRuntime.DeviceQuality.class)
    void parsesIndependentMissingAndExplicitValuesAndIgnoresTheOldKey(NativeRuntime.DeviceQuality quality)
        throws Exception {
        boolean eager = quality == NativeRuntime.DeviceQuality.HIGH;
        int retained = eager ? 30 : 10;
        for (var mode = 0; mode < 6; mode++) {
            var general = new JsonObject();
            if (mode == 1 || mode == 3 || mode == 5)
                general.addProperty("ModelScreenEagerLoading", !eager);
            if (mode == 2 || mode == 3 || mode == 5)
                general.addProperty("ModelRetentionCount", 17);
            if (mode == 4 || mode == 5)
                general.addProperty("UnusedModelRenderTargetLimit", 99);
            var root = new JsonObject();
            root.add("general", general);
            var file = directory.resolve("client-" + mode + ".json");
            Files.writeString(file, root.toString());
            var builder = new YsmConfigSpec.Builder();
            ClientConfig.init(builder, quality);
            builder.build().load(file);
            assertEquals(mode == 1 || mode == 3 || mode == 5 ? !eager : eager,
                ClientConfig.MODEL_SCREEN_EAGER_LOADING.get());
            assertEquals(mode == 2 || mode == 3 || mode == 5 ? 17 : retained, ClientConfig.MODEL_RETENTION_COUNT.get());
        }
    }

    @ParameterizedTest
    @EnumSource(NativeRuntime.DeviceQuality.class)
    void reloadsExplicitJsonValuesWithoutReplacingThemWithDefaults(NativeRuntime.DeviceQuality quality)
        throws Exception {
        var file = directory.resolve("client.json");
        var general = new JsonObject();
        general.addProperty("ModelScreenEagerLoading", false);
        general.addProperty("ModelRetentionCount", 123);
        var root = new JsonObject();
        root.add("general", general);
        Files.writeString(file, root.toString());
        for (int reload = 0; reload < 2; reload++) {
            var builder = new YsmConfigSpec.Builder();
            ClientConfig.init(builder, quality);
            builder.build().load(file);
            assertEquals(false, ClientConfig.MODEL_SCREEN_EAGER_LOADING.get());
            assertEquals(123, ClientConfig.MODEL_RETENTION_COUNT.get());
        }
    }
}
