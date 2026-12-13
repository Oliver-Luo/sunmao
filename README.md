# 榫卯 · SunMao

<p align="center">
  <img src="docs/preview/icon.jpg" width="96" alt="SunMao 3D App Icon" />
</p>

> **空间强类型可视数据流工坊（Spatial Strongly-Typed Visual Dataflow Workshop）**  
> **v5.0.0 · PICO Space Program 2026（PICO Spatial 赛道）** · 原生 Kotlin + PICO Spatial SDK 6.3.4 + SpatialUI  
> [中文](#中文) · [English](#english) · [3 分钟评审导览](#3-分钟评审体验指南) · [二次开发指南](EXTENDING.md) · [素材与依赖清单](ASSETS_MANIFEST.md)

![榫卯 v5.0 空间强类型可视数据流工坊（v5.0 新一轮实机采图后将把精修八卡实时 DAG 晋升为主封面）](docs/preview/cover.jpg)

---

## 中文

**《榫卯》不是传统 3D 木作拆解科普应用，而是一座运行在真实客厅里的「空间强类型可视数据流工坊」。**

告别杂乱的二维节点连线，我们借中国传统木作「同形入榫、异形不合」的物理契约重构空间编程——18 张**深胡桃黑漆嵌拉丝黄铜**空间卡片，采用**借传统榫卯形制抽象的三类现代空间几何接口**区分数据类型：**金色方榫** = 表格（`TABLE`）、**紫色菱形斜榫**（UI 简称「菱榫」，为提升 3D 远距辨识度提炼的当代几何榫形）= 图像（`IMAGE`）、**青蓝圆榫**（圆榫意象配球端对准）= 数值（`NUMBER`）。靠边轻贴，类型匹配即伴随清脆木响与金粉木屑物理入槽 6 mm，类型不合则触发磁力排斥与猩红警示晕；轻点收榫，即可将运行中的八卡有向无环图逐声折入落座在**胡桃木束铜落地展台**上的 2.6× **六柱鲁班锁意象木榫核**，继续跨越客厅以紫金弧光驱动墙面万花筒壁画实时演变。

### v5.0.0 核心特性
- **因果数据流可见化 + 卡片角色分层 + 木琴音画三向统一**：区分 `SOURCE / TRANSFORM / SINK` 视觉层级（标题 25 sp、求和主数值 55 sp 配「N 项入账」、`表盘`卡独立绘制紧凑弧形指针表盘、`小票机`卡呈棉纸出票摘要、`木琴`卡配五音共鸣条），并在真实修改账单/旋钮/时钟时沿增量求值拓扑依次点亮受影响卡片与 3D 脉冲光珠；彻底统一木琴显示音名、高亮琴键与音频频点（`CardCatalog` 单一数据源）。
- **物理入榫零糊团 + 六柱鲁班锁三阶段机械锁止 + 展台铭牌零遮挡**：同排相邻卡（接缝 ≤ 35 mm）取消退化贝塞尔导管回归纯粹 6 mm 物理入榫，跨行连线升级为 4–5.5 mm 纤细弧线与 8.5 mm 脉冲珠，折叠中统一读取实时世界坐标并平滑隐退导管杜绝悬空线；六柱鲁班锁升级 **X → Z → Y 三阶段机械锁止** 与 0.35 s 落锁停顿，端帽自发光压低至 0.16 还原浸油胡桃木与拉丝黄铜质感（鲁班锁核与落地展台合批核心组为 **11 个 3D 实体**，开图连线/光珠/火花采用预分配零 GC 池）；紧凑 `0.26 m` 黄铜铭牌左移至 `x = -0.79 m`，6 档眼高与头姿偏移下与底栏透视间距全 `> +0.020`。
- **高对比 64×64 万花筒 LUT + 壁画完整对称构图 + 15 秒鲁班循环**：预计算极坐标 LUT 增加深色花瓣轮廓与双金丝环纹，壁画居中完整保留 8/6/4 瓣对称图案且两侧暗色延展不裁切；壁画紫晶能量弧统一 `IMAGE` 紫晶语义并修复 `arcPhase` 周期边界跳变；一键启动 `15.0 s` 鲁班循环演示，连跑 50 轮堆内存完全平坦。
- **两大实用客厅模板 + 1 层可复用鲁班块 + 工具箱/首屏打磨**：
  - **个人预算仪**：5 行可编辑记账表（修改「手冲咖啡」¥38→¥48→¥58 跨越筛选阈值实时触发因果光波）→ 筛选 / 求和 → 桌面模拟表盘 + 锯齿棉纸热敏小票 + 木琴共鸣；
  - **番茄专注氛围台**：番茄钟 + 实时时钟 → 墙面万花筒色彩随专注度渐变 + 木琴报时；
  - **1 层可复用鲁班块**与**三列几何榫形工具箱**：每行卡片带方/菱/圆轮廓与输入输出简标，幽灵框内嵌极简目标轮廓并明确提示「点一下，接通表盘」。
- **成果离线导出（Markdown 账单报告 + JSON 无损快照）**：控制坞一键「导出成果」（或 `adb` 传入 `--es sunmao_cmd export`），免运行时权限原子写入应用目录 `files/exports/`（含时间戳文件与 `latest_report.md` / `latest_workspace.json`），同步复制账单摘要至系统剪贴板。

### 实机 / 模拟器截图（v5.0.0 新一轮采图后将把精修「八卡实时 DAG」晋升为商店主封面）

| | |
| --- | --- |
| ![个人预算仪工位](docs/preview/cover.jpg)<br>当前封面（下轮采图后移至详情图 2）· 个人预算仪（活表 → 筛选/求和 → 表盘 + 锯齿棉纸小票 + 木琴） | ![胡桃木束铜落地展台与六柱鲁班锁](docs/preview/shot-1.jpg)<br>详情图 1 · 胡桃木束铜落地展台、零遮挡黄铜铭牌与六柱鲁班锁持续驱动壁画 |
| ![八卡实时 DAG 双流叠图](docs/preview/shot-2.jpg)<br>下轮采图拟晋升主封面 · 八卡实时 Typed DAG、双输入叠图与空间壁画 | ![番茄专注氛围台模板](docs/preview/shot-3.jpg)<br>详情图 3 · 番茄专注氛围台（倒计时 + 实时壁画 + 音画统一木琴） |
| ![18 卡几何榫形工具箱](docs/preview/shot-4.jpg)<br>详情图 4 · 三列 18 卡木工工具箱 · 顶部一键直达模板与鲁班循环 | ![首次教学幽灵框](docs/preview/shot-5.jpg)<br>详情图 5 · 12 张学徒图谱首屏引导（「点一下，接通表盘」） |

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
- **自动化单测**：`41/41` JVM 单测全绿（含 6 档眼高与头姿偏移下的展台铭牌/房间组件 3D 透视零遮挡校验、木琴显示音名/高亮琴键/音频三向一致性校验、≤35 mm 物理入榫导管抑制校验、六柱鲁班锁 X→Z→Y 三阶段收榫与 64×64 万花筒对比度校验、`SunMaoExporter` Markdown 预算小票报告 / `schemaVersion=1` JSON 快照无损往返与原子落盘校验、`SunMaoCatalogValidator` 全量内置目录与内存态第 19 卡/第 13 蓝图扩展门禁、50 轮连续 `luban_cycle` 零泄漏平堆压测、`N×N` 全端口兼容矩阵、`10,000` 次随机 DAG 压测、24 卡增量求值 `p95 < 0.2 ms`、`50/50` SHA-256 原子持久化与 1 层鲁班块防错校验）。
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

### Highlights (v5.0.0)
- **Causal Dataflow Waves, Role-Differentiated Cards & Unified Wood Chime**: Clear visual hierarchy across `SOURCE / TRANSFORM / SINK` roles (55 sp Sum hero readout, built-in compact analog dial on Gauge cards, cotton-paper ticket summary on Receipt cards, 5-bar indicator on Chime cards) with topological downstream glow waves & real evaluation-driven 3D pulse beads; display note, lit marimba bar, and synthesized audio frequency share a single `CardCatalog` index.
- **Physical Joinery Seam Cleanup, 3-Stage X→Z→Y Lu Ban Seating & Zero-Overlap Plinth Nameplate**: Same-row adjacent joints (≤ 35 mm) seat physically with zero degenerate Bézier blobs, cross-row arcs use refined 4–5.5 mm conduits and 8.5 mm beads with fold-safe tapering, and the 6-bar Lu Ban Lock interlocks sequentially (X → Z → Y) with museum-craft oiled-walnut/brass PBR (`0.16` end-cap emissive; **11 entities** for the batched Lu Ban Lock + plinth core group, plus zero-allocation pre-allocated pools for open-DAG connectors/wires/beads/sparks). The compact `0.26 m` brass nameplate (`x = -0.79 m`) maintains `> +0.020` perspective clearance from the Dock across all 6 eye heights and head offsets.
- **High-Contrast 64×64 Kaleido LUT, Uncropped Wall Poster & 15 s Hero Loop**: Sharpened polar-mirror petal borders with dual brushed-gold filigree rings, uncropped centered mandala framing on the Wall Poster, uniform royal-amethyst `IMAGE` hero arc with jump-free `arcPhase`, and continuous `15.0 s` `luban_cycle` loop with flat heap over 50 cycles.
- **2 Practical Room Templates, Extensible Catalog, Offline Export & Verified Engineering**: Instant **Budget Station** and **Pomodoro Ambience** templates, 1-level reusable Lu Ban compound cards, geometric tenon icons & I/O guide in the Tool-Chest Drawer, permission-free Markdown/JSON export under `files/exports/`, and **`41/41` JVM unit tests passing** (including 3D perspective clearance for plinth nameplate & widgets, 3-way chime sync, adjacent seam suppression, 3-stage Lu Ban axis seating, `10,000` randomized DAG stress ops, `50/50` SHA-256 persistence, and an in-memory 19th-card / 13th-blueprint extension gate). See [EXTENDING.md](EXTENDING.md) and [ASSETS_MANIFEST.md](ASSETS_MANIFEST.md).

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
