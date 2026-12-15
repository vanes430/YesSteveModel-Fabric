package com.elfmcys.ysm.config;

import com.elfmcys.ysm.model.domain.ModelId;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ServerConfigSpecTest {
    @TempDir
    Path temp;

    @Test
    void rejectedReloadCannotChangeAcceptedValues() {
        var path = temp.resolve("server.json");
        write(path, strings("path:global:*"), false);
        var spec = ServerConfig.init();
        spec.load(path);
        var accepted = spec.policy();
        assertNotNull(accepted);
        write(path, strings("broken"), true);
        spec.load(path);
        assertFalse(ServerConfig.RESTRICTED_AUTH.get());
        assertSame(accepted, spec.policy());
        assertEquals(List.of("path:global:*"), ServerConfig.RESTRICTED_MODEL_LIST.get());
    }

    @Test
    void acceptedFilesPersistDefaultsAndRejectedFilesRemainUntouched() throws Exception {
        var path = temp.resolve("server.json");
        write(path, strings("path:global:*"), false);
        var spec = ServerConfig.init();
        spec.load(path);
        assertEquals(List.of("path:global:*"), ServerConfig.RESTRICTED_MODEL_LIST.get());
        assertTrue(Files.readString(path).contains("DefaultModelPath"));

        var rejected = new JsonObject();
        rejected.add("RestrictedModelList", strings("id:*", "broken"));
        rejected.addProperty("DefaultModelTexture", "bad");
        var rejectedText = rejected.toString();
        Files.writeString(path, rejectedText);
        spec.load(path);
        assertEquals(rejectedText, Files.readString(path));
        assertTrue(spec.policy().restricted("global:a", ModelId.parse("a/m")));
        assertEquals("default", ServerConfig.DEFAULT_MODEL_TEXTURE.get());
    }

    @Test
    void rawInvalidCandidatesAreNeverCorrectedIntoAnEmptyPolicy() throws Exception {
        var path = temp.resolve("server.json");
        var root = new JsonObject();
        root.add("RestrictedModelList", strings("path:global:*"));
        root.addProperty("DefaultModelTexture", "original");
        Files.writeString(path, root.toString());
        var spec = ServerConfig.init();
        spec.load(path);
        var accepted = spec.policy();
        assertNotNull(accepted);
        assertTrue(accepted.restricted("global:a", ModelId.parse("a/m")));

        var mixedTypes = strings("id:*");
        mixedTypes.add(9);
        var candidates = List.<JsonElement>of(com.google.gson.JsonParser.parseString("1"), strings("broken"),
            strings("id:*", "path:"), mixedTypes, strings("path:\udc00"));
        for (var invalid : candidates) {
            root.add("RestrictedModelList", invalid);
            root.addProperty("DefaultModelTexture", "rejected");
            var rejectedText = root.toString().replace("\udc00", "\\udc00");
            Files.writeString(path, rejectedText);
            spec.load(path);
            assertSame(accepted, spec.policy());
            assertEquals(rejectedText, Files.readString(path));
            assertEquals("original", ServerConfig.DEFAULT_MODEL_TEXTURE.get());
        }
        root.remove("RestrictedModelList");
        Files.writeString(path, root.toString());
        spec.load(path);
        assertFalse(spec.policy().restricted("global:a", ModelId.parse("a/m")));
        assertEquals("rejected", ServerConfig.DEFAULT_MODEL_TEXTURE.get());
    }

    @Test
    void firstInvalidConfigKeepsPublicationSealedUntilRecovery() {
        var path = temp.resolve("server.json");
        write(path, strings("broken"), false);
        var spec = ServerConfig.init();
        spec.load(path);
        assertNull(spec.policy());
        write(path, new JsonArray(), false);
        spec.load(path);
        assertNotNull(spec.policy());
        var recovered = spec.policy();
        write(path, strings("broken"), false);
        spec.load(path);
        assertSame(recovered, spec.policy());
    }

    private static JsonArray strings(String... values) {
        var result = new JsonArray();
        for (var value : values) {
            result.add(value);
        }
        return result;
    }

    private static void write(Path path, JsonArray rules, boolean restrictedAuth) {
        try {
            var root = new JsonObject();
            root.add("RestrictedModelList", rules);
            var scheduler = new JsonObject();
            scheduler.addProperty("RestrictedAuth", restrictedAuth);
            root.add("server_scheduler", scheduler);
            Files.writeString(path, root.toString());
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }
}
