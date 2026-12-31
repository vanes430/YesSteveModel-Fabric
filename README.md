# Yes Steve Model (Fabric 26.1.2 — Offline Client-Only)

> **Unofficial offline client-only fork** of [YesSteveModel-Fabric](https://github.com/LINGYAN2021/YesSteveModel-Fabric) (`3.0-dev` / **Minecraft 26.1.2 / Fabric**).
> All server, network, and remote-model code has been removed. The mod runs entirely on the local client: the local catalog is the only model authority, and nothing is sent to any server.

## Downloads & Release Files

Each GitHub Release on branch `v/26.1.2` produces 3 JARs with a matching 8-character SHA-256 `Assets hash` (`<hash8>`):

| File | Size | Purpose |
|---|---|---|
| `ysm-assets-<hash8>.jar` | ~25 MB | **Download once** (mod ID `ysm_assets`). Contains built-in models (`assets/ysm/builtin`) and native `ysm.dll`. Re-download only when `<hash8>` changes. |
| `ysm-<version>-update-<hash8>.jar` | ~6.8 MB | **Lightweight update** (mod ID `ysm`). Contains mod code, resources, and `ysm-assets-hash.txt`. Match `<hash8>` with your installed `ysm-assets-<hash8>.jar`. |
| `ysm-<version>-full.jar` | ~32–34 MB | All-in-one single JAR (optional). **Do not** install alongside `update.jar` (both use mod ID `ysm`). |

## Key Changes in This Fork

- **Fully offline client-only:**
  - Deleted the entire `com.elfmcys.ysm.network` package, server session/resource services, remote catalog/metadata fetchers, server capabilities, and all server-side commands/events/config.
  - `fabric.mod.json` declares `"environment": "client"` with a single client entrypoint.
  - Model selection, roaming state, and catalog projection are owned locally (`ClientSelectionOwner`, `ClientRoamingSession`, `ClientCatalogProjection`); the local catalog is the only authority.
- **Standard Gradle layout:**
  - Tests and verification helpers moved from `src/verification/*` to `src/test`, `src/shared`, `src/compiler-fixtures`, `src/benchmark`, `src/processorTest`, `src/sound`, `src/molang`, `src/mixin`, `src/native`, and `src/tools`.
- **English-only & cleaned repository:**
  - Removed all non-English `lang/*.json` files (keeping `en_us.json` only).
  - Removed unused porting/migration scripts, `docs/`, `porting/`, `tools/`, and `AGENTS.md`.
  - Translated root docs, configs, protos, and all `src/main/java` comments/javadocs to English.
- **Updated toolchain & fixes:**
  - Fabric API `0.155.5+26.1.2`
  - Gradle Wrapper `9.9.4` (official `services.gradle.org`)
  - `buildSrc` toolchain updated to Java 25
  - Fixed duplicate `extractBackground()` blur crash in `DisclaimerScreen` (`IllegalStateException: Can only blur once per frame` in MC 26.1.2).

## Controls

- **`Alt + Y`**: Open model selection GUI (first-time opens `DisclaimerScreen`).
- Animation roulette keybind works locally in both singleplayer and multiplayer.

## Building

Prerequisite: **JDK 25**.

The embedded `native/ysm.dll` is **Windows x64**. Tasks that need the native library (`generateBuiltinDefaultContract`, `generateBuiltinModelIndex`, `verifyBuiltinModelIndex`, `extractIncludeTestProto`) can only run on Windows; CI builds the mod jar on Ubuntu with those tasks excluded.

```bash
git clone https://github.com/vanes430/YesSteveModel-Fabric.git
cd YesSteveModel-Fabric
git checkout v/26.1.2

# Any OS (jar build, native-dependent tasks excluded)
./gradlew shadowJar -x test -x generateBuiltinDefaultContract -x generateBuiltinModelIndex -x verifyBuiltinModelIndex
```

## License

Unless otherwise stated, original code is licensed under the [Apache License 2.0](LICENSE). Third-party libraries and built-in model assets retain their respective licenses; see [NOTICE.md](NOTICE.md).
