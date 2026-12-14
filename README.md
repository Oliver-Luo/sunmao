# 榫卯 · SunMao

> **把程序，像木头一样拼起来。**

![主视觉海报](docs/preview/landscape.png)

![PICO OS 6](https://img.shields.io/badge/PICO%20OS-6-0F172A?style=flat-square)
![Spatial SDK 6.3.4](https://img.shields.io/badge/Spatial%20SDK-6.3.4-B45309?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?style=flat-square)
![MIT License](https://img.shields.io/badge/License-MIT-15803D?style=flat-square)
![Unit Tests 43/43](https://img.shields.io/badge/Unit%20Tests-43%2F43%20PASS-047857?style=flat-square)

[3分钟评委导览](#3-分钟评委体验指南) · [官方100分证据索引](#官方-100-分评审细则与可核验证据索引) · [空间多面板架构说明](#空间架构与多面板协同如实说明) · [二次开发指南(EXTENDING.md)](EXTENDING.md) · [实拍画廊](#实拍与功能展示画廊) · [作者五作合集](#作者-pico-space-program-2026-五作作品集索引) · [English](#english-executive-summary)

---

## 3 分钟评委体验指南

| 时段 | 建议操作 | 预期观察与体验重点 |
| --- | --- | --- |
| **0–10 s** | 直接启动应用（冷启动即进入全新 **三卡实时榫卯默认首屏**），轻点卡面参数按钮 | 眼前清爽展开 3 张胡桃木嵌黄铜卡片：`时钟`（青蓝圆榫）→ `噪点图`（紫晶菱榫）→ `万花筒`（翡翠 8 瓣），卡缝以 6 mm 物理入榫咬合，10 秒内即实时驱动右上墙面 `翡翠万花·01` 空间壁画持续演变；轻点卡面可即时切换纹样与对称瓣数。 |
| **10–60 s** | 点击底栏 **「折叠鲁班锁」** → 再点击 **「八卡DAG」** | **一敲收榫**：当前运行中的程序按 `X → Z → Y` 三阶段机械锁止，逐声折叠落座于胡桃木束铜落地展台上的 2.6× 六柱鲁班锁核，继续跨客厅拉出紫晶能量弧实时驱动壁画（此时可点 **「存为鲁班块」** 收入工具箱复用）；随后点 **「八卡DAG」** 一键展开完整 8 卡双流图谱，拖拽异形榫头靠拢可体验物理磁力排斥与猩红警示晕。 |
| **60–180 s** | 打开底栏 **「工具箱」**，依次切入 **「个人预算仪」** / **「番茄专注台」** / **「鲁班循环」** 并体验木琴联动与 **「导出」** | **「个人预算仪」** 中直接点击修改 5 行记账表（如「手冲咖啡」¥38→¥58），沿拓扑逐跳点亮因果光波，并同步联动桌面表盘、锯齿棉纸热敏小票与五音木琴共鸣 Widget；**「番茄专注台」** 以番茄钟 + 时钟驱动渐变壁画与木琴报时；工具箱三列可直接取出全部 18 种功能卡（含「木琴」等输出卡）与 12 套学徒图谱，底栏 **「导出」** 免权限离线输出 Markdown 账单报告与 JSON 快照。 |

<details>
<summary>ADB 快速跳转命令（可选，便于模拟器 / 真机直达重点场景）</summary>

```bash
# 1. 默认三卡实时榫卯首屏（时钟 → 噪点图 → 万花筒 → 实时空间壁画）
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow lean

# 2. 三卡首屏折叠为胡桃木展台六柱鲁班锁
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow lean_folded

# 3. 完整八卡实时双流 DAG / 八卡折叠态 / 15 秒自动鲁班循环演示
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban_folded
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban_cycle

# 4. 一键体验实用客厅模板（个人预算仪 / 番茄专注氛围台）
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow template_budget
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow template_pomodoro
```

</details>

---

## 官方 100 分评审细则与可核验证据索引

> 下表仅列出仓库中可直接运行与审阅的源码、测试及实机特性，不包含主观打分。

| 评审维度（权重） | 本作对应核心特性 | 可核验源码 / 工程证据 |
| --- | --- | --- |
| **创新（25 分）** | 借中国传统木作「同形入榫、异形不合」重构空间可视编程：三类现代 3D 几何榫头强类型契约（金色方榫 `TABLE` / 紫晶菱榫 `IMAGE` / 青蓝圆榫 `NUMBER`），同形 6 mm 物理入槽并奏木响，异形磁力弹开；一键把运行中 DAG 按 `X → Z → Y` 三阶段折入胡桃木展台 2.6× 六柱鲁班锁核并继续驱动客厅壁画 | `app/src/main/java/com/oliverluo/sunmao/graph/PortTypes.kt`、`app/src/main/java/com/oliverluo/sunmao/graph/DataflowGraph.kt`、`app/src/main/java/com/oliverluo/sunmao/scene/SunMao3DScene.kt`、`app/src/main/java/com/oliverluo/sunmao/scene/StaticBoxBatcher.kt` |
| **功能设计（25 分）** | 18 种强类型功能卡（支持单入、异形双入与 1 层可复用鲁班块）、Kahn 拓扑增量求值与防环检测、清爽三卡默认首屏 + 一键八卡双流 DAG、12 套渐进式学徒图谱、个人预算仪与番茄专注氛围台两大实用模板、4 块可联动空间结果 Widget、SHA-256 原子持久化与离线 Markdown/JSON 成果导出 | `app/src/main/java/com/oliverluo/sunmao/graph/CardCatalog.kt`、`app/src/main/java/com/oliverluo/sunmao/graph/ApprenticeBlueprints.kt`、`app/src/main/java/com/oliverluo/sunmao/graph/SunMaoExporter.kt`、`app/src/main/java/com/oliverluo/sunmao/graph/SunMaoPersistence.kt`、`app/src/main/java/com/oliverluo/sunmao/ui/RoomWidgetsView.kt` |
| **界面视觉（15 分）** | 深胡桃黑漆嵌拉丝黄铜视觉体系与 `SOURCE / TRANSFORM / SINK` 角色分层（求和卡 55 sp 大字读数、指针表盘卡、棉纸小票机卡、五音木琴共鸣卡）；同排 ≤ 35 mm 取消退化导管回归纯粹 6 mm 物理入榫，跨行采用 4–5.5 mm 纤细弧线与真实因果光珠；高对比 64×64 万花筒 LUT 与不裁切居中对称壁画；鲁班锁核与展台合批核心组仅 **11 个 3D 实体** | `app/src/main/java/com/oliverluo/sunmao/ui/SunMaoCardView.kt`、`app/src/main/java/com/oliverluo/sunmao/ui/RoomWidgetsView.kt`、`app/src/main/java/com/oliverluo/sunmao/scene/SunMao3DScene.kt`、`app/src/main/java/com/oliverluo/sunmao/scene/StaticBoxBatcher.kt` |
| **交互体验（15 分）** | 原生 `PicoTheme` / PICO SpatialUI（零 Material3），冷启动 10 秒看懂三卡入榫并一键切换八卡/鲁班锁；紧凑 `0.26 m` 展台黄铜铭牌在 54 视角（6 档眼高与头姿偏移）下与底栏透视零遮挡；12 复音单流式 `tanh` 软限幅实时 PCM 木琴与木响合成器，显示音名、高亮琴键与音频频点三向统一 | `app/src/main/java/com/oliverluo/sunmao/ui/SunMaoDockView.kt`、`app/src/main/java/com/oliverluo/sunmao/ui/ToolChestDrawerView.kt`、`app/src/main/java/com/oliverluo/sunmao/audio/SunMaoAudio.kt`、`app/src/test/java/com/oliverluo/sunmao/SunMaoHardeningTest.kt` |
| **完成度与开源（10 分）** | MIT 全量开源，纯离线运行且零敏感权限（`app/src/main/AndroidManifest.xml` 无任何 `<uses-permission>` 声明）；`43/43` JVM 单元测试全绿（含 18×18 全连接矩阵、10,000 次随机 DAG 压测、24 卡求值 `< 2 ms`、50 轮鲁班循环平堆压测、54 视角透视防遮挡、第 19 卡/第 13 图谱内存态扩展门禁与离线导出校验）；附 1 文件 30 行扩展指南与资产合规清单 | `app/src/main/AndroidManifest.xml`、`EXTENDING.md`、`ASSETS_MANIFEST.md`、`app/src/main/java/com/oliverluo/sunmao/graph/SunMaoCatalogValidator.kt`、`app/src/test/java/com/oliverluo/sunmao/`（43 项 `@Test`） |
| **路演与演示（10 分）** | 默认清爽三卡开场 + Dock 一键「折叠鲁班锁」/「八卡DAG」/「循环演示」（15 秒闭环）+ 完备 ADB 直达命令；配套 16:9 PICO OS 6 模拟器实拍画廊与演示视频 | `app/src/main/java/com/oliverluo/sunmao/platform/LaunchCommandBus.kt`、`app/src/main/java/com/oliverluo/sunmao/scene/SunMaoController.kt`、`docs/preview/landscape.png`、`docs/preview/detail-1.png`–`detail-5.png` |

---

## 空间架构与多面板协同如实说明

为了保证技术披露完全真实，以下说明本作的空间窗口承载方式：

- **单 Stage 多面板协同架构**：应用运行在单个 PICO Spatial **`DefaultStage`**（`app/src/main/AndroidManifest.xml` 配置 `pico.spatial.stage.style = 1`，即 `StageStyle.Mixed` 真实房间透视模式），在 `app/src/main/java/com/oliverluo/sunmao/content/HomeStage.kt` 的单一 `SpatialView` 内统一编排所有交互卡片面板、独立输出 Widget、工具箱与 3D 榫卯/鲁班锁实体，**并非** OS 级 Shared Space 多 `WindowContainer` 拆分架构。
- **单 Stage 内多面板协同清单**（全部定义于 `app/src/main/java/com/oliverluo/sunmao/content/HomeStage.kt`）：
  - **强类型功能卡面板池**（`MAX_CARD_SLOTS = 12` 预分配活跃槽位，动态实例化 `CardCatalog.kt` 中全部 **18 种强类型功能卡** 及用户保存的 1 层可复用鲁班块）：每张卡片均为独立可拖拽的 `AttachmentPanel`，靠边实时检测 6 mm 物理入榫或异形磁力排斥；
  - **4 块独立实时结果输出 Widget 面板**：`WallPosterWidget`（墙面实时万花筒壁画）、`DeskGaugeWidget`（桌面指针表盘）、`ReceiptWidget`（锯齿棉纸热敏小票）、`WoodChimeWidget`（五音木琴共鸣条），与主卡片实时同步，折叠为鲁班锁后仍持续更新；
  - **4 块辅助与控制空间面板**：`ToolChestDrawer`（三列几何榫形木工工具箱抽屉）、`BlueprintGhostOutline`（学徒图谱幽灵引导框）、`PlinthBrassNameplate`（落地展台零遮挡黄铜铭牌）与 `SunMaoDock`（`1.24×` 物理放大胡桃木嵌铜控制坞）；
  - **合批 3D 榫卯与零 GC 实体池**：胡桃木落地展台（25 盒合批为 1 实体）与六柱鲁班锁核合批核心组仅 **11 个 3D 实体**，开图连线、脉冲光珠与金粉木屑火花全部采用预分配零 GC 池，保证 50 轮连续 `luban_cycle` 堆内存平坦。

---

## 开源与二次开发入口

本项目以 **MIT 许可证** 全量开源，图求值、端口类型契约、学徒图谱校验、持久化与导出均为纯 Kotlin 零 Android 依赖实现，可在 JVM 上 3 秒内跑完全量门禁测试。

- **开发者实战指南**：阅读 [**`EXTENDING.md`**](EXTENDING.md) —— **1 个 Kotlin 文件、30 行代码新增一种强类型功能卡**（只需向 `CardCatalog.kt` 追加 1 条 `CardDefinition`，无需改动图引擎、3D 榫头渲染、Compose 卡面或三列工具箱；支持单输入与异形双输入，并由 `SunMaoCatalogValidator` 自动校验 `PortType` 契约与解锁可达性）。
- **素材与依赖合规清单**：见 [**`ASSETS_MANIFEST.md`**](ASSETS_MANIFEST.md)（100% 程序化 3D 几何、Canvas 纹理与实时 PCM 音频，零外部模型/音轨/字体，AI 辅助生成的图标已如实披露）。

### Top 3 可复用核心模块

| 模块 | 精确源码路径 | 复用价值 |
| --- | --- | --- |
| **强类型 DAG 引擎与目录门禁** | `app/src/main/java/com/oliverluo/sunmao/graph/PortTypes.kt`<br>`app/src/main/java/com/oliverluo/sunmao/graph/DataflowGraph.kt`<br>`app/src/main/java/com/oliverluo/sunmao/graph/SunMaoCatalogValidator.kt` | 纯 Kotlin 强类型端口契约、Kahn 拓扑增量求值、防环与 `Stale` 级联引擎，配合零依赖静态目录校验器，可直接复用至任意空间节点编排工具。 |
| **数据驱动 18 卡目录与离线导出器** | `app/src/main/java/com/oliverluo/sunmao/graph/CardCatalog.kt`<br>`app/src/main/java/com/oliverluo/sunmao/graph/SunMaoExporter.kt`<br>`app/src/main/java/com/oliverluo/sunmao/graph/SunMaoPersistence.kt` | 声明式节点注册范式（单文件新增节点即自动同步 UI 与 3D 接口）+ SHA-256 原子持久化 + 免权限 Markdown/JSON 导出管线。 |
| **静态多盒合批 3D 场景与流式木琴音频** | `app/src/main/java/com/oliverluo/sunmao/scene/StaticBoxBatcher.kt`<br>`app/src/main/java/com/oliverluo/sunmao/scene/SunMao3DScene.kt`<br>`app/src/main/java/com/oliverluo/sunmao/audio/SunMaoAudio.kt` | 面向 PICO Spatial SDK 的多子网格静态合批构建器（25 盒合批 1 实体）+ 12 复音 `tanh` 软限幅无削波实时 PCM 木琴/木响音频引擎。 |

### 本地测试与构建（JDK 21，Android SDK Platform 35）

```bash
# 运行全部 43 项 JVM 单元测试并构建 Release APK（无需连接头显）
./gradlew testDebugUnitTest assembleRelease
```

---

## 实拍与功能展示画廊

> 以下画面均取自 **PICO OS 6 模拟器真实运行截屏**（`v5.0.0`）。

| | |
| --- | --- |
| ![从三卡入门到八卡实时图谱与鲁班锁](docs/preview/detail-1.png)<br>**三幕演进**：01 10 秒看懂清爽三卡默认入榫 · 02 一键切入八卡双流 DAG · 03 `X→Z→Y` 三阶段收榫为六柱鲁班锁核 | ![多面板联动与 1 文件 30 行扩展](docs/preview/detail-2.png)<br>**多面板协同与二次开发**：大字求和 / 指针表盘 / 棉纸小票 / 五音木琴 4 块 Widget 联动 + `EXTENDING.md` 与 43 项单测 |
| ![默认三卡实时榫卯开场实拍](docs/preview/detail-3.png)<br>**默认三卡首屏实拍**：`时钟`（圆榫）→ `噪点图`（菱榫）→ `万花筒` 物理咬合并实时驱动右上墙面 `翡翠万花·01` 壁画 | ![六柱鲁班锁折叠态实拍](docs/preview/detail-4.png)<br>**一敲折成鲁班锁实拍**：胡桃木束铜展台 + 六柱鲁班锁核 + 零遮挡黄铜铭牌，跨客厅紫晶能量弧持续驱动壁画 |

![个人预算仪实用客厅模板实拍](docs/preview/detail-5.png)
*实用模板「个人预算仪」实拍：可编辑 5 行记账表 → 筛选 / 55 sp 大字求和 `¥443` → 同步联动桌面表盘、锯齿棉纸热敏小票与五音木琴共鸣 Widget。*

---

## English Executive Summary

**SunMao (《榫卯》, v5.0.0)** — *Snap programs together like living joinery.*

Built natively with **Kotlin + PICO Spatial SDK 6.3.4 + SpatialUI** (MIT License, fully offline, zero sensitive runtime permissions), SunMao is a **spatial strongly-typed visual dataflow workshop** inspired by the physical contract of traditional Chinese joinery ("matching joints interlock, mismatched shapes repel"):

- **Honest Single-Stage Multi-Panel Architecture**: Runs inside a single PICO Spatial `DefaultStage` (`StageStyle.Mixed`) whose `SpatialView` orchestrates **12 pre-allocated active card `AttachmentPanel`s** (instantiating all **18 typed card definitions** in `CardCatalog.kt` plus saved reusable Lu Ban blocks), **4 detached live output Widget panels** (Wall Poster, Desk Gauge, Thermal Receipt, Wood Chime), the **Tool-Chest Drawer**, **Ghost Blueprint**, **Plinth Brass Nameplate**, and **Control Dock** inside one shared 3D coordinate space (not OS-level Shared-Space multi-`WindowContainer`s).
- **10-Second Lean 3-Card Default Screen → 1-Tap Lu Ban Lock → 1-Tap 8-Card DAG**: Cold launch opens directly into a clean 3-card live pipeline (`Clock` —Round→ `Noise` —Diamond→ `Kaleidoscope`) driving the emerald wall mural in real time. Tap **「折叠鲁班锁」** to mechanically interlock the live graph (`X → Z → Y`) into a 2.6× six-bar Lu Ban Lock on a walnut-and-brass plinth while keeping the wall mural alive, or tap **「八卡DAG」** for the full dual-stream DAG.
- **Practical Templates, Offline Export & Real-Time Wood Chime Audio**: Includes **Budget Station** (live editable 5-row ledger → filter/sum → gauge + thermal receipt + 5-bar wood chime) and **Pomodoro Ambience** templates, 12 progressive Apprentice Blueprints, permission-free Markdown/JSON export under `files/exports/`, and a 12-voice soft-limited real-time PCM audio engine.
- **Extensible & Verified (`43/43` JVM Unit Tests)**: Follow [`EXTENDING.md`](EXTENDING.md) to add a new strongly-typed card in **1 Kotlin file and ≤ 30 lines**—guarded by `SunMaoCatalogValidator`, 54-viewpoint perspective-clearance checks, 10,000-op randomized DAG stress tests, and `./gradlew testDebugUnitTest assembleRelease`.

---

## 作者 PICO Space Program 2026 五作作品集索引

> **1 位独立作者 × 3 条官方赛道 × 5 套互不重复的空间交互机制**（全部以 MIT 开源，Unity 三作均配套完整可编译的伴生源码仓）。

| 作品 / App | 赛道 / Track | 技术栈 / Stack | 发布仓 / 伴生源码仓（MIT） | 核心空间机制 |
| --- | --- | --- | --- | --- |
| **《穿窗》ChuanChuang** | PICO Spatial | Kotlin · Spatial SDK 6.3.4 | [Oliver-Luo/chuanchuang](https://github.com/Oliver-Luo/chuanchuang)（含完整源码 & [EXTENDING.md](https://github.com/Oliver-Luo/chuanchuang/blob/main/EXTENDING.md)） | **多面板即物理玩法本体**：12 块真透黑曜石玻璃窗、四动词 32 关跨窗弹珠物理、9 窗三八度卡农环与 16 复音五声音阶 |
| **《榫卯》SunMao** *(本仓)* | PICO Spatial | Kotlin · Spatial SDK 6.3.4 | [Oliver-Luo/sunmao](https://github.com/Oliver-Luo/sunmao)（含完整源码 & [EXTENDING.md](EXTENDING.md)） | **强类型物理契约编程**：方/菱/圆三类 3D 榫头咬合 18 种功能卡、清爽三卡默认首屏、一敲折入六柱鲁班锁核与 4 块实时空间 Widget |
| **《阈界》LIMEN** | 沉浸内容 / OpenXR | Unity 6 · URP · SinglePassMultiview | 发布仓 [Oliver-Luo/limen-vr](https://github.com/Oliver-Luo/limen-vr) · Unity 源码 [Oliver-Luo/limen-vr-unity](https://github.com/Oliver-Luo/limen-vr-unity) | **非欧真立体传送门叙事**：零 RT 立体 Stencil 三世界传送门、18 枚单通道立体着色器、9,982 面雪花石膏巨手与 6 大跨门剧场 |
| **《时空果冻》TimeJelly** | Unity Spatial | Unity 6 · SpatialAdapter | 发布仓 [Oliver-Luo/timejelly](https://github.com/Oliver-Luo/timejelly) · Unity 源码 [Oliver-Luo/timejelly-unity](https://github.com/Oliver-Luo/timejelly-unity) | **X 轴即时间维度因果解谜**：8 秒物理冻结于青色时空果冻、24 关 72 结局全息图鉴墙、24,000 次比特确定性与 0-HLSL 双空间沙盘 |
| **《向阳》XiangYang** | Unity Spatial | Unity 6 · SpatialAdapter | 发布仓 [Oliver-Luo/xiangyang-sunroom](https://github.com/Oliver-Luo/xiangyang-sunroom) · Unity 源码 [Oliver-Luo/xiangyang-sunroom-unity](https://github.com/Oliver-Luo/xiangyang-sunroom-unity) | **双空间离线天文日照沙盘**：NOAA/Spencer 双精度求解、0-HLSL 解析光斑与 18 层楼遮挡裁切、1:1 客厅 ↔ 桌案剖面沙盘瞬切 |

---

## License

Released under the [MIT License](LICENSE). Assets & dependency provenance: [ASSETS_MANIFEST.md](ASSETS_MANIFEST.md).
