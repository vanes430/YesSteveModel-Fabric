# Yes Steve Model

> **本仓库是第三方移植分支，非官方。** 基于上游 [YesSteveModel](https://github.com/YesSteveModel/YesSteveModel) 的 `3.0-dev` 框架，
> 由 KIMIK3 与 DEEPSEEK 移植到 **Minecraft 26.1.2 / Fabric**。
> 支持开源模型与 v1/v2/v3 旧版加密模型，支持第一人称自定义手臂与自定义音效，详见文末「移植说明」。

## ⚠️ 警告

当前公开版本还未完成，不保证稳定性、数据安全、跨平台行为、API、代码结构或后续版本兼容性。请勿用于生产环境或重要存档，测试前务必备份游戏目录、世界和模型。

所有公开格式、Schema、内部协议和缓存布局均尚未冻结，在正式发布前大概率会出现破坏性变更，且不保证向后兼容。

## 文档

- 新版变更说明：
  - [玩家篇](docs/snapshot-release-notes/players.md)
  - [服务器管理员篇](docs/snapshot-release-notes/server-admins.md)
  - [创作者篇](docs/snapshot-release-notes/creators.md)
  - [附属模组与联动开发者篇](docs/snapshot-release-notes/addon-developers.md)
- [迁移概览](docs/migration-overview.md)
- [完整索引](docs/README.md)

## 许可证

- 除另有声明的内容外，本仓库的原创代码按 [Apache License 2.0](LICENSE) 开源。
- Asset Container Spec、Model Schema、规范性 Proto 快照及一致性要求是独立于 YSM 和 Minecraft 的标准，按 CC0 1.0 Universal 发布。
- 内置模型资产不适用 Apache-2.0；各资产目录中的 `ysm.json` 是其许可证的权威声明。
- 项目包含直接复制或修改的第三方代码以及随包依赖，详见 [NOTICE.md](NOTICE.md)。

Apache-2.0 不覆盖上述独立标准、内置资产或第三方作品；具体文件中的单独声明优先。

---

## 移植说明

本节由移植作者补充，不改动上文任何官方内容。

### 这是什么

上游只发布 Forge 版本。本分支把 `3.0-dev` 的代码移植到 **Minecraft 26.1.2 + Fabric**（Java 25），
移植与调试由 **KIMIK3 与 DEEPSEEK** 完成，代码基础来自上游的 `3.0-dev` / `dev/1.20` 分支。
最新同步包含上游 `fc05c33` 与 `81509d7`（Molang 解析和编译错误输出至动画日志）。

### 当前能力与缺口

| 能力 | 状态 |
| --- | --- |
| 开源模型（`.ysm` 及目录形式） | 支持 |
| v1 / v2 / v3 旧版加密模型 | 支持（原生层解密；v3 自动转换为当前容器） |
| 第一人称手臂 | 支持（自定义手臂模型、官方变换链、空手显示；主手持物时走原版物品渲染） |
| 自定义音效（模型自带音频） | 支持（转换管线写入音频资源、动画声音关键帧；Opus / Vorbis / PCM 解码） |
| Iris 光影 | 基础兼容（顶点格式 / 阴影 pass / entity id）；光影下的 PBR 贴图未接入 |
| 第三人称模型、纸娃娃、模型选择界面、动画轮盘 | 可用（模型卡片 PiP 3D 预览、页数与文字显示正常） |
| 单人 / 联机模型切换与专用服务端目录同步 | 可用 |

旧版模型文件格式（v1/v2/v3 `.ysm`、raw 目录、`.zip`/`.7z` 等）会自动转换并出现在选择页；
模型请放在实例目录的 `ysm/model` 或全局目录 `%LOCALAPPDATA%\ysm\model`（或 `YSM_HOME/model`）。
上游 3.0 不再扫描或自动迁移旧版 `config/yes_steve_model/custom`、`ysm/custom` 等目录，若需要请在更新后手动将模型移入 `ysm/model`。

### 关键技术实现

- **Forge → Fabric**：事件总线、capability、网络层、配置系统、注册全部改写为 Fabric API。
- **26.1.2 延迟 GUI 渲染管线**：适配 extract → submit → prepare → draw 四段式。模型选择界面的
  每格模型预览使用按用途派生独立 `PictureInPictureRenderState` 子类（每种用途独立 PiP 渲染器与离屏纹理），
  避免同帧多个同类状态互相覆盖；模型页页码、搜索提示、版本号等文字颜色补充 Alpha，确保正常显示。
- **原生矩阵字节序**：`getMatBuffer` 的 `nio()` 未指定 `nativeOrder()`，JOML 按大端写、
  原生层按小端读，矩阵全零导致背面剔除裁掉所有面（模型完全不显示）。
- **投影矩阵回传原生层**：`ProjectionMatrixBuffer.writeBuffer` 的结果挂在 `GpuBufferSlice` 上，
  原生渲染时经 `RenderSystem.getProjectionMatrixBuffer()` 取回，供纸娃娃与界面预览使用。
- **旧版模型支持**：Java 侧 `LegacyModelImporter` 对接原生层导入器，支持 legacy v1/v2/v3 单向转换；
  当前模型目录为 `ysm/model` 与全局 `%LOCALAPPDATA%\ysm\model`。
- **模型选择持久化**：修正 NBT 键名不一致（写 `model_hash` 却读 `model_id`），否则重登会丢模型只留旧贴图。
- **模型切换与专用服务端**：恢复每帧 `AnimationParallelTicker.beginFrame()`，修复单人切换模型不安装；
  专用服务端启动时激活模型目录扫描，修复服务端模型选择页找不到模型的问题。
- **贴图采样**：模型贴图强制临近取样（NEAREST），与旧版表现一致，避免缩小采样糊掉。
- **动画响应**：按下轮盘 / 快捷键立即本地播放，不等服务端回包；烘焙动画缓存键加入 render target id，修缓存乒乓。
  轮盘界面打开改为延迟切屏，避免 26.1.2 中同一按键事件立即关闭新界面。
- **第一人称手臂**：在 `renderHandsWithItems` 阶段渲染自定义手臂模型，每帧只画一次并隐藏副手骨骼；
  位置沿用原版 `renderPlayerArm` 变换链（含挥动），再按官方 `translate(±0.25, 1.8, 0) + scale(-1, -1, 1)` 对齐，
  修正手臂方向与手掌朝向问题。模型未就绪时退回原版手臂。
- **模型音频**：上游这条链路有多处是空的——`SoundStream` 没有字段、
  `ModelRenderTargetLoader` 把 sounds 硬写成空 Map、`ResourceHolder.soundHolder` 从不赋值、
  `CustomEntity.getSoundStream` 恒返回空，而且转换管线并不写出音频资源、
  animation proto 也没有声音关键帧字段。现在加载阶段预读容器里的全部音频、
  按模型登记 `ModelSoundHolder` 后按名取流；解码沿用已有的 Vorbis / Opus / PCM 实现
  与原生 Opus 解码器，动画声音关键帧随 proto 一并保留。
- **Iris 光影兼容**：开光影后实体 RenderType 会换成 Iris 的扩展顶点格式（在普通 ENTITY 顶点后追加
  `entity_id` / `mid_tex_uv` / `tangent`），字节数随之变化，原生层必须按对应布局解释缓冲。
  这里用反射读取 `IrisVertexFormats.ENTITY` 做同一性比较，再按顶点字节数 56 / 55 / 54 分派到
  原生侧的 `IRIS_56` / `IRIS_55` / `IRIS_54` 布局，同时接回阴影 pass 判定与 entity id。
  全部走反射是为了不给构建引入 Iris 的编译期依赖（未安装时自动退化）。

### 构建

前置：**JDK 25**。

仓库内嵌的 `native/ysm.dll` 是 **Windows x64** 原生库，所以开箱即用的构建目前**仅限 Windows x64**。
其他平台需要自行从 [YesSteveModel-Native](https://github.com/YesSteveModel/YesSteveModel-Native)
构建对应平台的原生库，替换 `native/` 下的文件，或通过 `YSM_NATIVE_PATH` 环境变量 /
`local.properties` 的 `ysm.native_path` 指向本机的库文件。

```bash
git clone https://github.com/LINGYAN2021/YesSteveModel-Fabric.git
cd YesSteveModel-Fabric
git checkout port/fabric-26.1.2

# Windows
gradlew.bat shadowJar -x test
# Linux / macOS
./gradlew shadowJar -x test
```

产物为 `build/libs/ysm-3.0-dev-fabric+mc26.1.2.jar`，放入游戏 `mods/` 目录即可。

CLONE 后无需任何额外准备：缺失的 `local.properties` 会自动生成模板，`src/generated/` 下的内置模型索引
由 `generateBuiltinModelIndex` 任务在构建时重建（该任务依赖 `native/ysm.dll`，因此原生库随仓库分发）。

### 许可证

本分支沿用上游许可证，未作改动：除非另有声明，原创代码按 [Apache License 2.0](LICENSE) 开源；
内置模型资产、独立标准与第三方作品的授权范围见 [LICENSE](LICENSE) 与 [NOTICE.md](NOTICE.md)。
