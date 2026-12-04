# 榫卯 · SunMao

<p align="center">
  <img src="docs/preview/icon.jpg" width="96" alt="SunMao 3D App Icon" />
</p>

> **v2.0.0 · PICO Space Program 2026（PICO Spatial 赛道）** · 原生 Kotlin + PICO Spatial SDK 6.3.4 + SpatialUI  
> [中文](#中文) · [English](#english) · [3 分钟评审导览](#3-分钟评审体验指南)

![榫卯 v2.0 英雄级 2.6× 3D 鲁班锁折叠与紫金弧光实时驱动壁画](docs/preview/cover.jpg)

---

## 中文

告别杂乱的二维节点连线，把中国传统木作「榫卯咬合」带进真实房间——18 张带胡桃木雕花边框的空间卡片拥有三种可辨识 3D 凹凸榫头（**金色方榫** = 表格、**紫色菱榫** = 图像、**青蓝圆榫** = 数值）。靠边轻贴，匹配类型即伴随清脆木响物理入槽 6 mm，不兼容类型则触发磁力排斥与猩红警告晕；最后轻轻一敲，把运行中的八卡有向无环图折成桌案上的一枚 3D 咬合鲁班锁，继续跨越客厅驱动墙面翡翠万花筒壁画实时演变。

### v2.0.0 核心特性
- **真有向无环图（Typed DAG）与 18 张活卡片**：
  - **4 张活数据源**：现场可编辑 5 行记账表、精密旋钮、实时时钟、番茄钟。
  - **10 张强类型变换卡**：支持 **2 输入汇聚**（对比 / 拼接 / 图像混合），以及万花筒、玉石色谱、噪点图、筛选、排序、公式与阈值卡。
  - **4 种常驻客厅组件**：墙面实时万花筒壁画、桌面模拟表盘、锯齿热敏小票与木琴共鸣条。
- **12 张渐进式学徒图谱 + 三列按榫形分类的木工工具箱抽屉**：通过半透明幽灵框引导从双卡循序解锁全部 18 卡，同时支持底栏一键 **全解锁** 进入自由工坊。
- **招牌时刻 · 2.6× 立体咬合鲁班锁折叠**：将运转中的 8 卡 DAG 逐声敲击折入胡桃木 / 雪松木 / 紫檀木 6 根立体榫柱组成的鲁班锁（带双层接地接触影），一条 10 段紫金弧形能量流与 4 颗脉冲光珠持续跨越客厅驱动墙面壁画；随时可一键 **拆开鲁班锁** 在空中恢复全部 8 张实时卡片。
- **物理类型防错与原子持久化**：所有拓扑连线、卡片位姿、可编辑表格行与常驻房间组件均支持原子化 JSON 持久化，重启秒恢复。

### 实机 / 模拟器截图（v2.0.0，16:9 实拍）

| | |
| --- | --- |
| ![八卡实时 DAG 展开态](docs/preview/shot-1.jpg)<br>八卡实时 Typed DAG · 胡桃木雕花边框与 3D 榫头 | ![夜间客厅鲁班锁折叠态](docs/preview/shot-2.jpg)<br>夜间透视 · 2.6× 立体鲁班锁紫金弧光驱动实时壁画 |
| ![18 卡三列木工工具箱抽屉](docs/preview/shot-3.jpg)<br>三列按榫形分类的 18 卡木工工具箱抽屉 | ![学徒图谱幽灵框引导](docs/preview/shot-4.jpg)<br>12 张渐进式学徒图谱 · 幽灵框低门槛上手 |
| ![可编辑 5 行记账表与物理类型排斥](docs/preview/shot-5.jpg)<br>可编辑 5 行记账表实时联动与物理榫形防错 | ![白天客厅鲁班锁英雄态](docs/preview/cover.jpg)<br>招牌时刻 · 八卡一敲折入鲁班锁，壁画持续运转 |

### 3 分钟评审体验指南
1. **体验八卡实时 DAG 展开态与一键折叠鲁班锁**：
   ```bash
   # 打开八卡实时有向无环图（时钟 + 旋钮 → 双路噪点 → 万花筒 → 双输入合图 + 木琴 + 墙面壁画）
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --es roadshow luban --ez clear_save true
   ```
   点击底栏 **折叠鲁班锁 / 拆开鲁班锁**，观察八卡入榫并持续驱动墙面壁画。
2. **直达 2.6× 英雄级鲁班锁折叠态**：
   ```bash
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --es roadshow luban_folded --ez clear_save true
   ```
3. **打开 18 卡木工工具箱抽屉或查看可编辑记账表 / 物理排斥**：
   ```bash
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ei blueprint 5 --ez unlock_all true --es demo drawer --ez clear_save true
   adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ei blueprint 3 --es demo repel --ez clear_save true
   ```

### 工程验证与构建
- **自动化单测**：`17/17` JVM 测试套件全通过（完整 `18×18` 端口兼容矩阵、`10,000` 次随机 DAG 变异与成环压测、24 卡增量求值 `p95 = 0.113 ms`、`50/50` SHA-256 JSON 持久化校验）。
- **稳定性压测**：30 秒实机/模拟器连续运行内存稳定（PSS `158 → 137 MB`），零每帧对象分配、零网络依赖。
- **本地构建（JDK 21，Android SDK 35）**：
  ```bash
  ./gradlew testDebugUnitTest :app:assembleRelease
  ```

---

## English

A native spatial typed-DAG micro-workflow and woodworking studio built with **PICO Spatial SDK 6.3.4** and **SpatialUI**.

Snap carved walnut-framed translucent cards edge-to-edge in your real room via sculpted 3D interlocking mortise-and-tenon joints (**Gold Square** = Table, **Amethyst Diamond** = Image, **Cyan Round Dowel** = Number). Wire branching and 2-input merging dataflows without spaghetti wires, hear tactile wood-block and marimba resonance as live data flows, and collapse a running 8-card graph knock-by-knock into a tabletop 2.6× 3D interlocking **Lu Ban Lock** that keeps driving your living-room wall poster via an arched energy stream.

### Highlights (v2.0.0)
- **Typed DAG Engine & 18 Live Cards**: 4 live editable sources (5-row editable expense table, dial, real-time clock, Pomodoro timer), 10 typed transforms (including 2-input Compare, Join, and Image Blend), and 4 lasting room widgets (Wall Poster, Desk Gauge, Thermal Receipt Strip, Acoustic Wood Chime).
- **12 Progressive Apprentice Blueprints & 3-Column Tool-Chest Drawer**: Step-by-step ghost outlines unlock all 18 cards sorted by tenon shape, with a 1-tap *Unlock All* sandbox mode.
- **Signature Moment — Hero 2.6× 3D Lu Ban Lock Collapse**: Collapses an active 8-card DAG into a 6-bar rosewood/cedar/pearwood burr lock seated with a double contact shadow while a 10-segment arched amethyst-and-gold pulse stream keeps updating the live Wall Poster in real time.
- **Verified Engineering**: `17/17` JVM test suites passing (`18×18` port matrix, `10,000` randomized DAG mutation/cycle stress tests, `0.113 ms` p95 incremental evaluation for 24 cards, `50/50` SHA-256 atomic JSON round-trip persistence).

---

## PICO Space Program 2026 四部曲 · Project Portfolio

| 作品 / App | 赛道 / Track | 技术栈 / Stack | 一句话介绍 / Summary |
| --- | --- | --- | --- |
| [《穿窗》ChuanChuang](https://github.com/Oliver-Luo/chuanchuang) | PICO Spatial | Kotlin · Spatial SDK 6.3.4 | 摆动、旋转、叠放与缩放玻璃窗，32 关谜题与 9 窗 240° 剧场卡农环 |
| [《阈界 LIMEN》](https://github.com/Oliver-Luo/limen-vr) | 沉浸内容 / OpenXR | Unity 6 · URP · SinglePassMultiview | 温暖阁楼三扇立体传送门、3×2 跨门信物 6 大隐藏剧场与「那只手就是你」终章 |
| [《时空果冻》TimeJelly](https://github.com/Oliver-Luo/timejelly) | Unity Spatial | Unity 6 · SpatialAdapter | 冻结 8 秒因果的房间青色果冻，4 章 24 关 72 重结局与过去自己跨时空击掌 |
| **《榫卯》SunMao** *(本仓)* | PICO Spatial | Kotlin · Spatial SDK 6.3.4 | 传统木作凹凸榫卯拼装 18 卡真 Typed DAG，一键折成桌案 2.6× 立体鲁班锁驱动客厅壁画 |

## License
Released under the [MIT License](LICENSE).
