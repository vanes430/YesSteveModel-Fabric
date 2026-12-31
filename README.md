# Yes Steve Model

> **This repository is an unofficial third-party port.** Based on the `3.0-dev` framework of the upstream [YesSteveModel](https://github.com/YesSteveModel/YesSteveModel),
> ported to **Minecraft 26.1.2 / Fabric** by KIMIK3 and DEEPSEEK.
> Supports open-source models and legacy v1/v2/v3 encrypted models, first-person custom arms, and custom sound effects. See "Porting Notes" at the end of this document for details.

## ⚠️ Warning

The current public version is not yet complete. Stability, data safety, cross-platform behavior, API, code structure, and future version compatibility are not guaranteed. Do not use it in production environments or on important saves; always back up your game directory, worlds, and models before testing.

All public formats, schemas, internal protocols, and cache layouts are not yet frozen. Breaking changes are highly likely before the official release, and backward compatibility is not guaranteed.

## Documentation

- Release notes for the new version:
  - [Players](docs/snapshot-release-notes/players.md)
  - [Server Administrators](docs/snapshot-release-notes/server-admins.md)
  - [Creators](docs/snapshot-release-notes/creators.md)
  - [Addon & Integration Developers](docs/snapshot-release-notes/addon-developers.md)
- [Migration Overview](docs/migration-overview.md)
- [Full Index](docs/README.md)

## License

- Unless otherwise stated, the original code in this repository is open-sourced under the [Apache License 2.0](LICENSE).
- The Asset Container Spec, Model Schema, normative Proto snapshots, and conformance requirements are standards independent of YSM and Minecraft, released under CC0 1.0 Universal.
- Built-in model assets are not covered by Apache-2.0; `ysm.json` in each asset directory is the authoritative statement of its license.
- The project includes directly copied or modified third-party code as well as bundled dependencies; see [NOTICE.md](NOTICE.md) for details.

Apache-2.0 does not cover the independent standards, built-in assets, or third-party works mentioned above; individual notices in specific files take precedence.

---

## Porting Notes

This section is added by the port authors without modifying any of the official content above.

### What is this?

Upstream only releases a Forge version. This branch ports the `3.0-dev` codebase to **Minecraft 26.1.2 + Fabric** (Java 25).
The porting and debugging were done by **KIMIK3 and DEEPSEEK**, based on the upstream `3.0-dev` / `dev/1.20` branch.
The latest sync includes upstream `fc05c33` and `81509d7` (outputting Molang parsing and compilation errors to the animation log).

### Current Capabilities and Gaps

| Capability | Status |
| --- | --- |
| Open-source models (`.ysm` and directory format) | Supported |
| v1 / v2 / v3 legacy encrypted models | Supported (decrypted in native layer; v3 automatically converted to current container) |
| First-person arms | Supported (custom arm model, official transform chain, empty-hand display; vanilla item rendering when holding an item in main hand) |
| Custom sound effects (model-bundled audio) | Supported (conversion pipeline writes audio resources and animation sound keyframes; Opus / Vorbis / PCM decoding) |
| Iris shaders | Basic compatibility (vertex format / shadow pass / entity id); PBR textures under shaders are not yet connected |
| Third-person model, paperdoll, model selection GUI, animation wheel | Working (model card PiP 3D preview, page numbers, and text render normally) |
| Singleplayer / multiplayer model switching and dedicated server directory sync | Working |

Legacy model file formats (v1/v2/v3 `.ysm`, raw directories, `.zip`/`.7z`, etc.) are automatically converted and appear on the selection page.
Place models in the instance directory `ysm/model` or the global directory `%LOCALAPPDATA%\ysm\model` (or `YSM_HOME/model`).
Upstream 3.0 no longer scans or automatically migrates legacy `config/yes_steve_model/custom`, `ysm/custom`, or similar directories; if needed, manually move models into `ysm/model` after updating.

### Key Technical Implementations

- **Forge → Fabric**: Event bus, capabilities, networking layer, config system, and registration have all been rewritten using Fabric API.
- **26.1.2 deferred GUI rendering pipeline**: Adapted to the four-stage extract → submit → prepare → draw pipeline. Each model preview slot in the model selection GUI uses a dedicated `PictureInPictureRenderState` subclass derived per purpose (each purpose has its own PiP renderer and offscreen texture), avoiding multiple states of the same type overwriting each other in the same frame; alpha values were added to text colors for model page numbers, search hints, version numbers, etc., so they display properly.
- **Native matrix byte order**: `getMatBuffer`'s `nio()` did not specify `nativeOrder()`, causing JOML to write big-endian while the native layer read little-endian, resulting in all-zero matrices and backface culling removing all faces (models did not render at all).
- **Projection matrix passed back to native layer**: The result of `ProjectionMatrixBuffer.writeBuffer` is attached to a `GpuBufferSlice` and retrieved via `RenderSystem.getProjectionMatrixBuffer()` during native rendering for use by the paperdoll and GUI previews.
- **Legacy model support**: Java-side `LegacyModelImporter` bridges to the native-layer importer to support one-way conversion of legacy v1/v2/v3 models; current model directories are `ysm/model` and global `%LOCALAPPDATA%\ysm\model`.
- **Model selection persistence**: Fixed NBT key mismatch (writing `model_hash` while reading `model_id`), which otherwise caused models to be lost on relog, leaving only the old texture.
- **Model switching and dedicated server**: Restored per-frame `AnimationParallelTicker.beginFrame()`, fixing model switching not installing in singleplayer; activated model directory scanning on dedicated server startup, fixing the issue where the server model selection page could not find models.
- **Texture sampling**: Model textures force nearest-neighbor sampling (`NEAREST`), consistent with the legacy behavior, avoiding blurriness during minification.
- **Animation responsiveness**: Pressing the wheel / hotkey immediately plays locally without waiting for the server response; added render target id to the baked animation cache key to fix cache ping-pong. Opening the wheel GUI is changed to a delayed screen switch to prevent the same key event in 26.1.2 from immediately closing the newly opened screen.
- **First-person arms**: Renders the custom arm model during the `renderHandsWithItems` stage, drawing only once per frame and hiding the offhand bone; positioning follows the vanilla `renderPlayerArm` transform chain (including swinging), then aligns with the official `translate(±0.25, 1.8, 0) + scale(-1, -1, 1)` to fix arm direction and palm orientation. Falls back to the vanilla arm when the model is not ready.
- **Model audio**: Upstream had several empty links in this chain—`SoundStream` had no fields, `ModelRenderTargetLoader` hardcoded sounds to an empty Map, `ResourceHolder.soundHolder` was never assigned, `CustomEntity.getSoundStream` always returned empty, the conversion pipeline did not write audio resources, and the animation proto lacked sound keyframe fields. Now the loading stage pre-reads all audio from the container, registers `ModelSoundHolder` per model, and fetches streams by name; decoding reuses existing Vorbis / Opus / PCM implementations and the native Opus decoder, and animation sound keyframes are preserved in the proto.
- **Iris shader compatibility**: When shaders are enabled, the entity RenderType is swapped to Iris's extended vertex format (appending `entity_id` / `mid_tex_uv` / `tangent` after the normal ENTITY vertex), changing the byte size, so the native layer must interpret the buffer using the corresponding layout. Here, reflection is used to read `IrisVertexFormats.ENTITY` for identity comparison, then dispatches by vertex byte size 56 / 55 / 54 to the native-side `IRIS_56` / `IRIS_55` / `IRIS_54` layouts, while also restoring shadow pass detection and entity id. Everything uses reflection to avoid introducing a compile-time dependency on Iris (gracefully degrades when Iris is not installed).

### Building

Prerequisite: **JDK 25**.

The embedded `native/ysm.dll` in the repository is a **Windows x64** native library, so out-of-the-box builds are currently **limited to Windows x64**.
On other platforms, you must build the corresponding platform's native library yourself from [YesSteveModel-Native](https://github.com/YesSteveModel/YesSteveModel-Native) and replace the file in `native/`, or point to a local library file via the `YSM_NATIVE_PATH` environment variable or `ysm.native_path` in `local.properties`.

```bash
git clone https://github.com/LINGYAN2021/YesSteveModel-Fabric.git
cd YesSteveModel-Fabric
git checkout port/fabric-26.1.2

# Windows
gradlew.bat shadowJar -x test
# Linux / macOS
./gradlew shadowJar -x test
```

The artifact is `build/libs/ysm-3.0-dev-fabric+mc26.1.2.jar`; place it in the game's `mods/` directory.

No extra preparation is needed after cloning: a missing `local.properties` template is automatically generated, and the built-in model index under `src/generated/` is rebuilt at build time by the `generateBuiltinModelIndex` task (which depends on `native/ysm.dll`, so the native library is distributed with the repository).

### License

This branch inherits the upstream license without changes: unless otherwise stated, original code is open-sourced under the [Apache License 2.0](LICENSE); for the licensing scope of built-in model assets, independent standards, and third-party works, see [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).
