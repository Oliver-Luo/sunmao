# 榫卯 · SunMao

<p align="center">
  <img src="docs/preview/icon.jpg" width="96" alt="SunMao 3D App Icon" />
</p>

> **v3.0.0 · PICO Space Program 2026（PICO Spatial 赛道）** · 原生 Kotlin + PICO Spatial SDK 6.3.4 + SpatialUI  
> [中文](#中文) · [English](#english) · [3 分钟评审导览](#3-分钟评审体验指南)

![榫卯 v3.0 雕刻胡桃木落地展台 + 黄铜铭牌 + 2.6× 立体鲁班锁与紫金弧光驱动壁画](docs/preview/cover.jpg)

---

## 中文

告别杂乱的二维节点连线，把中国传统木作「榫卯咬合」带进真实房间——18 张带胡桃木雕花边框的空间卡片拥有三种可辨识 3D 凹凸榫头（**金色方榫** = 表格、**紫色菱榫** = 图像、**青蓝圆榫** = 数值）。靠边轻贴，匹配类型即伴随清脆木响与金粉火花物理入槽 6 mm，不兼容类型则触发磁力排斥与猩红警告晕；最后轻轻一敲，把运行中的八卡有向无环图折入落座在**雕刻胡桃木实木展台**上的 2.6× 立体鲁班锁，继续跨越客厅驱动墙面万花筒壁画实时演变。

### v3.0.0 核心特性
- **雕刻胡桃木落地展台 + 拉丝黄铜铭牌**：落地贴合客厅地面的多层胡桃木展台配拉丝黄铜束边、台面黑曜石垫与 26 sp 高清铭牌（`鲁班锁 · 八卡运转中`），彻底消除悬空感。
- **`luban_cycle` 15 秒英雄循环 + 3D 贝塞尔防穿卡线 + 玉石流沙噪点画布**：
  - 展开态全部连线升级为绕避卡面的优雅 3D 二次贝塞尔拱弧，配 12 枚预分配咬合金粉火花；
  - 噪点卡采用 C1 连续玉石云纹/年轮有机流沙画布，丝滑无马赛克感；
  - 一键启动 `15.0 s` 无缝循环演示（8 卡运转 → 逐声敲击收拢入展台 → 紫金弧光驱动壁画 → 火花爆开还原 8 卡），连跑 50 轮堆内存完全平坦。
- **两大实用客厅模板 + 1 层可复用鲁班块**：
  - **个人预算仪**：5 行可编辑记账表 → 筛选 / 求和 → 桌面模拟表盘 + 锯齿热敏小票 + 木琴预警；
  - **番茄专注氛围台**：番茄钟 + 实时时钟 → 墙面万花筒色彩随专注度渐变 + 木琴报时；
  - **1 层可复用鲁班块**：将折叠鲁班锁一键「存为鲁班块」收入工具箱，自动推导外部强类型榫形、跨重启持久化、异形榫靠近触发物理排斥，严格禁止多层嵌套。
- **真 Typed DAG 18 活卡片 + 12 张学徒图谱**：4 活数据源 + 10 变换卡（含 2 输入对比/并表/叠图）+ 4 常驻客厅组件，三列按榫形分类的木工工具箱抽屉。

### 实机 / 模拟器截图（v3.0.0，16:9 实拍）

| | |
| --- | --- |
| ![八卡实时 DAG 3D 贝塞尔弧线与玉石云纹噪点](docs/preview/shot-1.jpg)<br>八卡实时 Typed DAG · 3D 贝塞尔弧线与有机玉石云纹/年轮噪点 | ![夜间客厅胡桃木展台与鲁班锁](docs/preview/shot-2.jpg)<br>夜间透视 · 胡桃木展台、拉丝黄铜铭牌与紫金弧光驱动壁画 |
| ![个人预算仪实用模板](docs/preview/shot-3.jpg)<br>实用模板 · 个人预算仪（活表 → 表盘 + 热敏小票 + 木琴） | ![番茄专注氛围台模板](docs/preview/shot-4.jpg)<br>实用模板 · 番茄专注氛围台（倒计时 + 实时壁画 + 木琴） |
| ![18 卡工具箱与模板快捷入口](docs/preview/shot-5.jpg)<br>三列 18 卡木工工具箱 · 顶部一键直达模板与鲁班循环 | ![白天胡桃木落地展台与 2.6× 鲁班锁主视觉](docs/preview/cover.jpg)<br>招牌时刻 · 2.6× 立体鲁班锁落座胡桃木展台，持续驱动壁画 |

### 3 分钟评审体验指南
1. **一键观看 15 秒完整鲁班循环（8 卡运转 → 逐声入榫 → 展台流光驱动壁画 → 爆开还原）**：
   ```bash
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban_cycle
   ```
2. **直达胡桃木展台 + 黄铜铭牌静态特写 / 展开态**：
   ```bash
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban_folded
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban
   ```
3. **3 秒体验两大实用客厅模板与保存可复用鲁班块**：
   ```bash
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow template_budget
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow template_pomodoro
   ```

### 工程验证与构建
- **自动化单测**：`22/22` JVM 单测全绿（含 50 轮连续 `luban_cycle` 零泄漏平堆压测、`18×18` 端口兼容矩阵、`10,000` 次随机 DAG 压测、24 卡增量求值 `p95 = 0.099 ms`、`50/50` SHA-256 原子持久化与 1 层鲁班块防错校验）。
- **本地构建（JDK 21，Android SDK 35）**：
  ```bash
  ./gradlew testDebugUnitTest :app:assembleRelease
  ```

---

## English

A native spatial typed-DAG micro-workflow and woodworking studio built with **PICO Spatial SDK 6.3.4** and **SpatialUI**.

Snap carved walnut-framed translucent cards edge-to-edge via sculpted 3D interlocking mortise-and-tenon joints (**Gold Square** = Table, **Amethyst Diamond** = Image, **Cyan Round Dowel** = Number). Wire branching and 2-input merging graphs with card-avoiding 3D Bézier conduits and gold joinery sparks, then collapse a running 8-card graph knock-by-knock onto a **carved walnut floor-to-tabletop plinth** with a brushed-brass nameplate while an arched energy stream continues driving your living-room wall poster in real time.

### Highlights (v3.0.0)
- **Carved Walnut Display Plinth & Brushed-Brass Nameplate**: Grounded floor-to-tabletop plinth (`y = 0.00 m..1.06 m`, zero floor gap) with obsidian inlay pad, brass trim, and crisp 26 sp nameplate beneath the rotating 2.6× Lu Ban Lock.
- **`luban_cycle` 15 s Hero Loop, 3D Bézier Wires & Organic Marble Noise**: Full 15.0 s continuous cycle (`8 cards running → knock-by-knock fold → arched beam to poster → spark burst unfold`), card-avoiding pooled 3D Bézier arcs, 12 pooled snap sparks, and silky C1 fractal jade/walnut noise thumbnails.
- **2 Practical Room Templates & 1-Level Reusable Lu Ban Block**: Instant **Budget Station** (5-row editable table → Desk Gauge + Thermal Receipt + Wood Chime) and **Pomodoro Ambience** templates; save any collapsed Lu Ban Lock to the Tool-Chest Drawer as a single typed compound card surviving restarts with physical mismatch rejection (no nesting).
- **Verified Engineering**: `22/22` JVM tests passing (`50` consecutive `luban_cycle` cycles with flat heap, `10,000` randomized DAG stress ops, `0.099 ms` p95 incremental eval for 24 cards, `50/50` SHA-256 persistence).

---

## PICO Space Program 2026 四部曲 · Project Portfolio

| 作品 / App | 赛道 / Track | 技术栈 / Stack | 一句话介绍 / Summary |
| --- | --- | --- | --- |
| [《穿窗》ChuanChuang](https://github.com/Oliver-Luo/chuanchuang) | PICO Spatial | Kotlin · Spatial SDK 6.3.4 | 1.3 m 三八度金属框 9 窗卡农光琴、3D 跨窗彗星光带、32 关谜题与风铃/古琴双音色 |
| [《阈界 LIMEN》](https://github.com/Oliver-Luo/limen-vr) | 沉浸内容 / OpenXR | Unity 6 · URP · SinglePassMultiview | 螺旋石砌灯塔扫海光锥、无字 3×2 黄铜徽章墙、6 大跨门剧场与星夜升空巨手终章 |
| [《时空果冻》TimeJelly](https://github.com/Oliver-Luo/timejelly) | Unity Spatial | Unity 6 · SpatialAdapter | 四章色板精雕道具、24 关 72 结局全息图鉴墙、24,000 次全确定性与 L24 跨时空击掌 |
| **《榫卯》SunMao** *(本仓)* | PICO Spatial | Kotlin · Spatial SDK 6.3.4 | 18 卡真 Typed DAG、胡桃木落地展台 2.6× 鲁班锁 15s 循环、双实用模板与可复用鲁班块 |

## License
Released under the [MIT License](LICENSE).
