# 榫卯 · SunMao

<p align="center">
  <img src="docs/preview/icon.jpg" width="96" alt="SunMao 3D App Icon" />
</p>

> **空间强类型可视数据流工坊（Spatial Strongly-Typed Visual Dataflow Workshop）**  
> **v4.0.0 · PICO Space Program 2026（PICO Spatial 赛道）** · 原生 Kotlin + PICO Spatial SDK 6.3.4 + SpatialUI  
> [中文](#中文) · [English](#english) · [3 分钟评审导览](#3-分钟评审体验指南) · [二次开发指南](EXTENDING.md) · [素材与依赖清单](ASSETS_MANIFEST.md)

![榫卯 v4.0 零透视遮挡个人预算仪工位、深胡桃黑漆嵌铜卡片与锯齿棉纸小票](docs/preview/cover.jpg)

---

## 中文

**《榫卯》不是传统 3D 木作拆解科普应用，而是一座运行在真实客厅里的「空间强类型可视数据流工坊」。**

告别杂乱的二维节点连线，我们借中国传统木作「同形入榫、异形不合」的物理契约重构空间编程——18 张**深胡桃黑漆嵌拉丝黄铜**空间卡片，采用**借传统榫卯形制抽象的三类现代空间几何接口**区分数据类型：**金色方榫** = 表格（`TABLE`）、**紫色菱形斜榫**（UI 简称「菱榫」，为提升 3D 远距辨识度提炼的当代几何榫形）= 图像（`IMAGE`）、**青蓝圆榫**（圆榫意象配球端对准）= 数值（`NUMBER`）。靠边轻贴，类型匹配即伴随清脆木响与金粉木屑物理入槽 6 mm，类型不合则触发磁力排斥与猩红警示晕；轻点收榫，即可将运行中的八卡有向无环图逐声折入落座在**胡桃木束铜落地展台**上的 2.6× **六柱鲁班锁意象木榫核**，继续跨越客厅以紫金弧光驱动墙面万花筒壁画实时演变。

### v4.0.0 核心特性
- **3D 透视零遮挡工位 + 深胡桃黑漆嵌铜工艺 + 精雕房间组件**：彻底消除个人预算仪与番茄专注台中房间组件与卡片、底栏的 4 处 3D 透视重叠（新增透视非重叠自动化单测，37 项单测全绿）；移除乳白背板（`Material.None`）升级深胡桃黑漆木面板与阶梯式拉丝黄铜嵌角，房间实物同步精雕为锯齿边象牙棉纸热敏小票、24 刻度深板岩仪表盘、浸油花梨木风铃与深度调优的胡桃木/黄铜 PBR 鲁班锁核。
- **胡桃木束铜落地展台 + 拉丝黄铜铭牌**：落地贴合客厅地面的多层胡桃木展台配拉丝黄铜束边、台面黑曜石垫与 26 sp 高清铭牌（`鲁班锁 · 八卡运转中`），彻底消除悬空感。
- **`luban_cycle` 15 秒英雄循环 + 3D 贝塞尔防穿卡线 + 玉石流沙噪点画布**：
  - 展开态全部连线升级为绕避卡面的优雅 3D 二次贝塞尔拱弧，配 12 枚预分配咬合金粉火花；
  - 噪点卡采用 C1 连续玉石云纹/年轮有机流沙画布，丝滑无马赛克感；
  - 一键启动 `15.0 s` 无缝循环演示（8 卡运转 → 逐声敲击收拢入展台 → 六柱木榫核紫金弧光驱动壁画 → 火花爆开还原 8 卡），连跑 50 轮堆内存完全平坦。
- **两大实用客厅模板 + 1 层可复用鲁班块**：
  - **个人预算仪**：5 行可编辑记账表（含「今日小票」「旅行预算」「木工耗材」预设）→ 筛选 / 求和 → 桌面模拟表盘 + 锯齿热敏小票 + 木琴预警；
  - **番茄专注氛围台**：番茄钟 + 实时时钟 → 墙面万花筒色彩随专注度渐变 + 木琴报时；
  - **1 层可复用鲁班块**：将折叠木榫核一键「存为鲁班块」收入工具箱，自动推导外部强类型榫形、跨重启持久化、异形榫靠近触发物理排斥，严格禁止多层嵌套。
- **可扩展 Typed DAG 18 活卡片 + 12 张学徒图谱 + 自动校验器**：4 活数据源 + 10 变换卡（含 2 输入对比/并表/叠图）+ 4 常驻客厅组件，三列按榫形分类的木工工具箱抽屉；运行时与 UI 全面解除卡数/图谱上限硬编码，内置纯 Kotlin `SunMaoCatalogValidator` 保障扩展拓扑与强类型安全。
- **成果离线导出（Markdown 账单报告 + JSON 无损快照）**：控制坞一键「导出成果」（或 `adb` 传入 `--es sunmao_cmd export`），免运行时权限原子写入应用目录 `files/exports/`（含时间戳文件与 `latest_report.md` / `latest_workspace.json`），同步复制账单摘要至系统剪贴板，支持跨会话/跨设备无损带出头显。

### 实机 / 模拟器截图（v3.0.0，16:9 实拍）

| | |
| --- | --- |
| ![八卡实时 DAG 3D 贝塞尔弧线与玉石云纹噪点](docs/preview/shot-1.jpg)<br>八卡实时 Typed DAG · 3D 贝塞尔弧线与有机玉石云纹/年轮噪点 | ![夜间客厅胡桃木束铜展台与六柱木榫核](docs/preview/shot-2.jpg)<br>夜间透视 · 胡桃木束铜落地展台、拉丝黄铜铭牌与紫金弧光驱动壁画 |
| ![个人预算仪实用模板](docs/preview/shot-3.jpg)<br>实用模板 · 个人预算仪（活表 → 表盘 + 热敏小票 + 木琴） | ![番茄专注氛围台模板](docs/preview/shot-4.jpg)<br>实用模板 · 番茄专注氛围台（倒计时 + 实时壁画 + 木琴） |
| ![18 卡工具箱与模板快捷入口](docs/preview/shot-5.jpg)<br>三列 18 卡木工工具箱 · 顶部一键直达模板与鲁班循环 | ![白天胡桃木束铜落地展台与 2.6× 六柱木榫核主视觉](docs/preview/cover.jpg)<br>招牌时刻 · 2.6× 六柱鲁班锁意象木榫核落座胡桃木束铜展台，持续驱动壁画 |

### 3 分钟评审体验指南
1. **一键观看 15 秒完整鲁班循环（8 卡运转 → 逐声入榫 → 展台流光驱动壁画 → 爆开还原）**：
   ```bash
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban_cycle
   ```
2. **直达胡桃木束铜展台 + 黄铜铭牌静态特写 / 展开态**：
   ```bash
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban_folded
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban
   ```
3. **3 秒体验两大实用客厅模板与保存可复用鲁班块**：
   ```bash
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow template_budget
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow template_pomodoro
   ```

### 工程验证、构建与开源文档
- **自动化单测**：`31/31` JVM 单测全绿（含 `SunMaoExporter` Markdown 预算小票报告 / `schemaVersion=1` JSON 快照无损往返与原子落盘校验、`SunMaoCatalogValidator` 全量内置目录与内存态第 19 卡/第 13 蓝图扩展门禁、50 轮连续 `luban_cycle` 零泄漏平堆压测、`N×N` 全端口兼容矩阵、`10,000` 次随机 DAG 压测、24 卡增量求值 `p95 = 0.099 ms`、`50/50` SHA-256 原子持久化与 1 层鲁班块防错校验）。
- **本地构建（JDK 21，Android SDK Platform 35）**：确保已导出 `ANDROID_HOME` 或在仓库根目录配置 `local.properties`（`sdk.dir=...`）：
  ```bash
  ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
  ```
- **二次开发与合规清单**：
  - [EXTENDING.md](EXTENDING.md) — 《10 分钟新增一张榫卯卡 / 一套新蓝图》开发者指南
  - [ASSETS_MANIFEST.md](ASSETS_MANIFEST.md) — 原创资产、程序化音频/几何与依赖许可清单

---

## English

**SunMao (《榫卯》) is a native spatial strongly-typed visual dataflow workshop** built with **PICO Spatial SDK 6.3.4** and **SpatialUI** (not a traditional 3D mortise-disassembly encyclopedia).

Inspired by the physical contract of traditional Chinese joinery ("matching joints interlock, mismatched shapes repel"), SunMao turns spatial programming into tactile woodworking: 18 translucent cards with **walnut-and-brass mitered frames** connect via **three modern 3D geometric tenon connectors abstracted from traditional joinery** (**Gold Square** = Table, **Amethyst Diamond Oblique** = Image, **Cyan Round** = Number). Bring compatible edges close to snap 6 mm with crisp synthesized wood knocks and gold joinery sparks; mismatched types physically repel with a crimson flash. Tap once to collapse a running 8-card DAG knock-by-knock onto a **walnut-and-brass floor-to-tabletop plinth** as a rotating **2.6× six-bar Lu Ban Lock-inspired wooden core**, while an arched energy stream continues driving your living-room wall poster in real time.

### Highlights (v3.0.0)
- **Walnut-and-Brass Display Plinth & Brushed-Brass Nameplate**: Grounded floor-to-tabletop plinth (`y = 0.00 m..1.06 m`, zero floor gap) with obsidian inlay pad, brass trim, and crisp 26 sp nameplate beneath the rotating 2.6× six-bar Lu Ban Lock-inspired wooden core.
- **`luban_cycle` 15 s Hero Loop, 3D Bézier Wires & Organic Marble Noise**: Full 15.0 s continuous cycle (`8 cards running → knock-by-knock fold → arched beam to poster → spark burst unfold`), card-avoiding pooled 3D Bézier arcs, 12 pooled snap sparks, and silky C1 fractal jade/walnut noise thumbnails.
- **2 Practical Room Templates & 1-Level Reusable Lu Ban Block**: Instant **Budget Station** (5-row editable table → Desk Gauge + Thermal Receipt + Wood Chime) and **Pomodoro Ambience** templates; save any collapsed Lu Ban Lock to the Tool-Chest Drawer as a single typed compound card surviving restarts with physical mismatch rejection (no nesting).
- **Extensible Catalog, Offline Export & Verified Engineering**: Dynamic card/blueprint sizing with pure-Kotlin `SunMaoCatalogValidator`, permission-free Markdown/JSON workshop & budget receipt export under `files/exports/` (`latest_report.md` / `latest_workspace.json` + clipboard summary), and `31/31` JVM tests passing (`SunMaoExporter` report & schema v1 SHA-256 round-trip, `50` consecutive `luban_cycle` cycles with flat heap, `10,000` randomized DAG stress ops, `0.099 ms` p95 incremental eval for 24 cards, `50/50` SHA-256 persistence, and an in-memory 19th-card / 13th-blueprint extension test). See [EXTENDING.md](EXTENDING.md) and [ASSETS_MANIFEST.md](ASSETS_MANIFEST.md).

---

## PICO Space Program 2026 四部曲 · Project Portfolio

| 作品 / App | 赛道 / Track | 技术栈 / Stack | 一句话介绍 / Summary |
| --- | --- | --- | --- |
| [《穿窗》ChuanChuang](https://github.com/Oliver-Luo/chuanchuang) | PICO Spatial | Kotlin · Spatial SDK 6.3.4 | 1.3 m 三八度金属框 9 窗卡农光琴、3D 跨窗彗星光带、32 关谜题与风铃/古琴双音色 |
| [《阈界 LIMEN》](https://github.com/Oliver-Luo/limen-vr) | 沉浸内容 / OpenXR | Unity 6 · URP · SinglePassMultiview | 螺旋石砌灯塔扫海光锥、无字 3×2 黄铜徽章墙、6 大跨门剧场与星夜升空巨手终章 |
| [《时空果冻》TimeJelly](https://github.com/Oliver-Luo/timejelly) | Unity Spatial | Unity 6 · SpatialAdapter | 四章色板精雕道具、24 关 72 结局全息图鉴墙、24,000 次全确定性与 L24 跨时空击掌 |
| **《榫卯》SunMao** *(本仓)* | PICO Spatial | Kotlin · Spatial SDK 6.3.4 | 空间强类型可视数据流工坊 · 18 卡真 Typed DAG、胡桃木束铜展台 2.6× 木榫核 15s 循环、双实用模板与可复用鲁班块 |

## License
Released under the [MIT License](LICENSE).
