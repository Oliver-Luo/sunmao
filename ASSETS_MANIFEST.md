# 素材与依赖来源清单 · Assets & License Manifest —《榫卯》(SunMao)

> **Project**: 《榫卯》SunMao (`com.oliverluo.sunmao`)  
> **Repository License**: MIT License — Copyright © 2026 Oliver-Luo  
> **Last Verified**: 2026-12-05 (v3.0.0)

---

## 1. 原创资产声明 · Original Assets

| 类别 / Category | 仓库路径 / Repository Path | 来源与制作方式 / Provenance | 许可证 / License |
| --- | --- | --- | --- |
| 源代码 / Source Code | `app/src/main/java/com/oliverluo/sunmao/**`, `app/src/test/**` | 作者 100% 原创 Kotlin 源码（Typed DAG 引擎、可扩展 18 卡目录、12 学徒图谱、2 实用模板、1 级可复用鲁班块、`SunMaoCatalogValidator` 校验器、胡桃木束铜展台 3D 场景与 26 项单测） | MIT |
| 3D 网格与生成视觉 / 3D Geometry & Procedural Canvas | `SunMao3DScene.kt`、Compose Canvas 程序化绘制（胡桃木束铜落地展台、拉丝黄铜铭牌、2.6× 六柱鲁班锁意象木榫核、方榫/菱形斜榫/圆榫几何接头、3D 贝塞尔导管、有机玉石/年轮噪点与万花筒壁画） | 100% 运行时程序化几何与数学分形纹理，无第三方 3D 模型或外部贴图 | MIT |
| 音频与音效 / Audio & SFX | `app/src/main/java/com/oliverluo/sunmao/audio/SunMaoAudio.kt`（`0` 个 `.wav`/`.ogg`/`.mp3` 文件） | 100% 运行时实时 PCM 合成（`AudioTrack` 静态缓冲合成木琴五声音阶、榫头入槽木响、类型排斥提示音与鲁班锁敲击折叠音效），无外部音频采样 | MIT |
| 字体 / Typography | 无内嵌字体文件（`0` 个 `.ttf`/`.otf` 文件） | 仅调用 Android / PICO OS 系统默认字体（`FontFamily.Default` / `FontFamily.Monospace`） | 系统内置 / OS Built-in |
| 文案与示例数据 / Copy & Sample Tables | `CardCatalog.kt`, `ApprenticeBlueprints.kt`, `SunMaoController.kt` | 100% 原创交互文案与通用生活/木作示例条目（如手冲咖啡、牛肉面、花梨木、老杉方、蜂蜡油、黄铜包角等）；传统木作术语「榫卯」「鲁班锁」属公有领域传统文化通用名词，无任何第三方品牌、人名或引文 | MIT |
| 应用图标 / App Launcher Icon | `app/src/main/res/drawable/icon_3d_layer_0.png`, `icon_3d_sdf_0.png`, `app/src/main/res/mipmap-xxxhdpi/ic_spatial_launcher.png`, `docs/preview/icon.jpg` | 作者通过 AI 图像生成工具定向创作的 1024×1024 原创玻璃金榫卡扣图标（无任何第三方商标、角色或受保护形象），再经 `pico-cli project icon create` 转换为 PICO 3D 图标图层与 SDF | MIT（原创美术；AI 辅助生成声明） |
| 仓库预览截图 / Preview Gallery | `docs/preview/cover.jpg`, `docs/preview/shot-1.jpg` .. `shot-5.jpg` | 直接截取自本应用在 PICO Spatial 环境中的真实运行画面 | MIT |
| 发布媒体（本地目录，`.gitignore` 忽略）/ Publishing Media | `assets/icon.jpg`, `assets/landscape.png`, `assets/demo-cover.png`, `assets/detail-1..5.png`, `assets/demo.mp4` | 仅用于 PICO VibeLab 商店发布上传（不纳入 Git 源码库），全部源自本应用原创图标与实机/模拟器录屏 | MIT |

---

## 2. 平台模板残留资产 · Platform SDK Template Assets

以下文件随 PICO Spatial SDK 官方项目脚手架自动生成（目前未被应用代码或清单主动引用，受 PICO SDK 许可约束）：

| 文件路径 / Path | 大小 / Size | 用途说明 / Role | 许可证 / License |
| --- | :---: | --- | --- |
| `app/src/main/assets/box.usdz` | 217 KB | PICO Spatial SDK 默认模板样例模型（应用代码未引用） | PICO SDK EULA |
| `app/src/main/res/drawable/ic_launcher_foreground.png` | 456 KB | Android/PICO 模板默认自适应图标前景（`AndroidManifest.xml` 实际使用 `@mipmap/ic_spatial_launcher`） | PICO SDK EULA |
| `app/src/main/res/drawable/icon_3d_layer_1.png`, `icon_3d_sdf_1.png` | 151 KB / 20 KB | PICO 模板默认第二图层（`drawables_3d.xml` 仅引用 `layer_0` / `sdf_0`） | PICO SDK EULA |

---

## 3. 第三方与平台 SDK 依赖 · Third-Party & SDK Dependencies

| 依赖 / Dependency | 版本 / Version | 来源 / Source | 许可证 / License | 是否打包入 APK |
| --- | --- | --- | --- | :---: |
| PICO Spatial SDK BOM (`com.pico.spatial:bom`, `core`, `ui-*`, `sense`, `tracking`) | `6.3.4` | PICO 官方公开 Maven（`artifact.bytedance.com/repository/Volcengine`） | PICO SDK EULA | 是 |
| Kotlin Standard Library & Gradle Plugins (`org.jetbrains.kotlin.*`) | `2.1.20` | Maven Central / Gradle Plugin Portal | Apache-2.0 | 是（运行时库） |
| Android Gradle Plugin (`com.android.application`) | `8.13.2` | Google Maven | Apache-2.0 | 否（仅构建） |
| AndroidX (`core-ktx`, `appcompat`, `annotation`, `compose.ui:ui-tooling*`) | `1.13.0` / `1.6.1` / `1.7.0` | Google Maven | Apache-2.0 | 是 |
| Gradle Wrapper (`gradle/wrapper/gradle-wrapper.jar`) | `8.13` | Gradle Official | Apache-2.0 | 否（仅构建） |
| JUnit 4 / AndroidX Test (`junit:junit`, `androidx.test.ext:junit`, `espresso-core`) | `4.13.2` / `1.3.0` / `3.7.0` | Maven Central / Google Maven | EPL-1.0 / Apache-2.0 | 否（仅测试） |

---

## 4. 零第三方版权与隐私声明 · Zero Third-Party IP & Privacy Attestation

- 本项目**不包含**任何第三方商业软件、游戏、影视、音乐、字体或商标资产（无外部模型、无外部贴图、无外部音轨、无第三方字体文件）。
- 全部数据流卡片、榫卯类型系统、木作可视化、程序化声学合成及持久化逻辑均为作者原创实现，并对 AI 辅助生成的图标素材作出如实披露。
- 本应用完全离线运行，**不声明** `INTERNET` 或任何敏感运行时权限，**不收集**任何用户个人数据（PII）。
