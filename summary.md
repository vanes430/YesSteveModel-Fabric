# Full Client-Side Audit Summary

Audit performed by 3 parallel research subagents across `network/`, `model/session/`, `model/selection/`, `client/gui/`, `client/input/`, and `client/renderer/`.

---

## Root Cause (Fixes Most Symptoms at Once)

### 1. `network/NetworkHandler.java:74-76` — `isChannelPresent(Connection)`
- **Current:** `return connection != null && connection.isConnected();`
- **Problem:** Returns `true` on **every** multiplayer server (even servers without YSM).
- **Cascade impact:**
  - `ClientModelSession.java:65-70` enters `State.NEGOTIATING` forever (waiting for a `ServerHello` that never arrives) instead of `State.LOCAL`.
  - `ClientModelSession.java:161` leaves `worldRuntimePermission(...)` stuck at `RuntimePermission.PENDING`.
  - `ClientModelSession.java:533` returns `defaultOnly()` from `catalog()` — **hiding all custom models** from `C:\Users\ACER\AppData\Local\ysm\model`.
  - `ClientSelectionOwner.java:217-225, 449, 697` keeps `canSwitchModel()` and `permitsSelectionOf(...)` returning `false`.
- **Fix:** Return `false` unconditionally in `isChannelPresent(Connection)` so every connection uses `State.LOCAL`.

---

## Secondary Findings

### 2. `model/session/client/ClientModelSession.java`
- Lines `125-131`: `canSwitchModel()` returns a server-controlled flag (`serverFlags(boolean allowed)`). Default/force `true` for pure client-side mode.
- Lines `161, 533`: Downstream of `State.NEGOTIATING` (resolved automatically once `isChannelPresent` returns `false`).

### 3. `model/selection/ClientSelectionOwner.java`
- Lines `217-225, 274, 449, 697`: `canSwitchModel()`, `permitsSelectionOf(...)`, `begin(...)`, `usableLocalTarget(...)`, and `qualified(Intent)` all gate non-intrinsic selections on `host.canSwitchModel()` / `playerInstanceId`. Once `ClientModelSession` enters `State.LOCAL`, these should allow local selection unconditionally.

### 4. `model/service/ClientModelService.java`
- Line `346`: `openConnection(connection, ClientConfig.NETWORK_SESSION_MODE.get(), NetworkHandler.isChannelPresent(connection), !Minecraft.getInstance().isLocalServer())` — `missingServerNotice` uses `!isLocalServer()`; decoupling it avoids spurious server notices in full client-side mode.
- Line `755`: `createExportEnvironment` checks `Minecraft.getInstance().getSingleplayerServer() == server`.

### 5. `client/command/sub/ClientModelCommand.java`
- Line `28`: Sends `connection.sendCommand("ysm model reload")` to the server before/instead of always running client-side `ClientModelService.instance().reloadLocalCatalog()`.

### 6. `client/gui/PlayerModelScreen.java`
- Line `20`: Unused `import com.elfmcys.ysm.config.ServerConfig;`
- Lines `96-98, 104-106, 110-111, 368`: Gated on `service.selection() != null` (resolved once session enters `State.LOCAL`).
- Lines `349-357`: `requiresAuthorization(entry)` checks `session.remoteSnapshot().grants()`.
- Lines `445-446`: Shows `"..."` while `selection.isWaitingForSelectionOrInstall()`.

### 7. `client/input/`
- `AnimationRouletteKey.java:8` & `PlayerModelScreenKey.java:9`: Unused `import com.elfmcys.ysm.config.ServerConfig;`
- `AnimationRouletteKey.java:37`: Unused local variable `owner`.

---

## Verified Clean
- **No outbound C2S packets:** `NetworkHandler.isRemoteChannelPresent()` returns `false`, and `NetworkHandler.sendToServer(...)` closes payloads and returns `0`.
- **No external HTTP/telemetry/update-checker calls:** Zero network clients exist in `src/main/java/`. The only URL check is `AuthorButton.java:182` (opens an author's link only when clicked by the user).
- **No active `ServerConfig` reads in `client/`:** Only the 3 unused imports listed above.
