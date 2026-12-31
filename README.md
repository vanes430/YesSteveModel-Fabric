# Yes Steve Model (Fabric 26.1.2 — Full Client-Side)

> **Unofficial full client-side fork** of [YesSteveModel-Fabric](https://github.com/LINGYAN2021/YesSteveModel-Fabric) (`3.0-dev` / **Minecraft 26.1.2 / Fabric**).
> Translated to English, stripped of non-English locale/docs/porting scripts, and modified to run **100% client-side** (no outbound packets sent to any server).

## Downloads & Release Files

Each GitHub Release on branch `v/26.1.2` produces 3 JARs with a matching 8-character SHA-256 `Assets hash` (`<hash8>`):

| File | Size | Purpose |
|---|---|---|
| `ysm-assets-<hash8>.jar` | ~25 MB | **Download once** (mod ID `ysm_assets`). Contains built-in models (`assets/ysm/builtin`) and native `ysm.dll`. Re-download only when `<hash8>` changes. |
| `ysm-<version>-update-<hash8>.jar` | ~6.8 MB | **Lightweight update** (mod ID `ysm`). Contains mod code, resources, and `ysm-assets-hash.txt`. Match `<hash8>` with your installed `ysm-assets-<hash8>.jar`. |
| `ysm-<version>-full.jar` | ~32–34 MB | All-in-one single JAR (optional). **Do not** install alongside `update.jar` (both use mod ID `ysm`). |

## Key Changes in This Fork

- **Full client-side mode:**
  - `NetworkHandler.isRemoteChannelPresent()` always returns `false`.
  - `NetworkHandler.sendToServer(...)` closes payloads and returns `0` immediately (zero packets sent to vanilla or YSM servers).
  - Removed server channel gates from `PlayerModelScreenKey`, `AnimationRouletteKey`, and `PlayerModelScreen`.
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

The embedded `native/ysm.dll` is **Windows x64**, so full builds (including built-in model index generation) run on Windows x64 via GitHub Actions (`.github/workflows/build.yml`).

```bash
git clone https://github.com/vanes430/YesSteveModel-Fabric.git
cd YesSteveModel-Fabric
git checkout v/26.1.2

# Windows (full build with native ysm.dll)
set YSM_NATIVE_PATH=%CD%\native\ysm.dll
gradlew.bat shadowJar -x test
```

## License

Unless otherwise stated, original code is licensed under the [Apache License 2.0](LICENSE). Third-party libraries and built-in model assets retain their respective licenses; see [NOTICE.md](NOTICE.md).
