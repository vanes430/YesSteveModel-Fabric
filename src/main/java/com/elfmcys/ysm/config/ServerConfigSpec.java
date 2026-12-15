package com.elfmcys.ysm.config;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.config.spec.YsmConfigSpec;
import com.elfmcys.ysm.model.session.server.RestrictedModelPolicy;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Validates the restricted-model policy before accepting the JSON configuration. */
public final class ServerConfigSpec {
    private static final Gson GSON = new Gson();

    private final YsmConfigSpec values;
    private volatile @Nullable RestrictedModelPolicy policy;

    ServerConfigSpec(YsmConfigSpec values) {
        this.values = values;
    }

    public @Nullable RestrictedModelPolicy policy() {
        return policy;
    }

    public synchronized void load(Path file) {
        RestrictedModelPolicy next = RestrictedModelPolicy.parse(List.of());
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                JsonElement parsed = GSON.fromJson(reader, JsonElement.class);
                if (parsed != null && parsed.isJsonObject()) {
                    JsonObject root = parsed.getAsJsonObject();
                    JsonElement candidate = root.get("RestrictedModelList");
                    if (candidate != null) {
                        next = RestrictedModelPolicy.parse(GSON.fromJson(candidate, List.class));
                    }
                }
            } catch (Exception error) {
                YesSteveModel.LOGGER.error("Rejected server configuration; the previous policy remains active", error);
                return;
            }
        }
        values.load(file);
        policy = next;
    }
}
