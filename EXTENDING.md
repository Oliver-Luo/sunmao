# 如何在 1 个 Kotlin 文件、30 行代码内为《榫卯》新增一种强类型功能卡 · Extending SunMao

> **English Summary** — **SunMao (《榫卯》)** is built around a data-driven, strongly-typed visual dataflow architecture. Every card's 3D mortise-and-tenon connectors, cycle-safe incremental evaluation, Tool-Chest Drawer grouping, and default spatial card UI are generated automatically from `CardDefinition` declarations in [`CardCatalog.kt`](app/src/main/java/com/oliverluo/sunmao/graph/CardCatalog.kt). Adding a new typed card takes **1 Kotlin file and ≤ 30 lines of code**—no changes to the graph engine, 3D scene renderer, or Compose UI are required—and is guarded by the zero-dependency JVM test suite (`./gradlew testDebugUnitTest`).

本指南面向希望基于《榫卯》(SunMao) 进行二次开发的开发者。所有运行时与 UI 计数均动态读取 `CardCatalog.allDefinitions.size` 与 `ApprenticeBlueprints.blueprints.size`，**新增一张强类型功能卡无需改动控制器、Compose 渲染或 3D 榫卯网格代码**。

---

## 0. 架构一览：为什么只改 1 个文件即可生效

《榫卯》将强类型数据流契约与空间渲染完全解耦，核心职责分布如下：

| 源码路径 | 核心职责 | 新增卡片时是否需改动 |
| --- | --- | --- |
| `app/src/main/java/com/oliverluo/sunmao/graph/PortTypes.kt` | 定义强类型接口枚举 `PortType`（`方榫/菱榫/圆榫`）、`CardRole`、`CardDefinition`、`CardParam`、`DataValue` | 无需改动 |
| `app/src/main/java/com/oliverluo/sunmao/graph/CardCatalog.kt` | **唯一必改文件**：声明卡片 ID 常量并向 `allDefinitions` 追加 `CardDefinition` | **必填（≤ 30 行）** |
| `app/src/main/java/com/oliverluo/sunmao/graph/DataflowGraph.kt` | 自动执行 `N×N` 类型匹配校验（`TypeMismatch`）、Kahn 拓扑增量求值、防环检测（`CycleDetected`）与断连 `DataValue.Stale` 级联 | 无需改动 |
| `app/src/main/java/com/oliverluo/sunmao/scene/SunMao3DScene.kt` | `bindSlotPorts()` 根据 `inputPorts`（0..2 槽）与 `outputType` 自动挂载 3D 凹凸榫头与因果脉冲光珠 | 无需改动 |
| `app/src/main/java/com/oliverluo/sunmao/ui/SunMaoCardView.kt` | `GenericOutputVisual()` 自动按返回类型渲染数值大字、表格/筛选删除线视图或 64×64 程序化图像，并在顶栏自动生成参数循环按钮 | 无需改动（仅定制交互时才改） |
| `app/src/main/java/com/oliverluo/sunmao/ui/ToolChestDrawerView.kt` | 按 `primaryTenonGroup` 自动归类进「■ 方榫 · 表格 / ◆ 菱榫 · 图像 / ● 圆榫 · 数值」三列工具箱并刷新总数 | 无需改动 |
| `app/src/main/java/com/oliverluo/sunmao/graph/ApprenticeBlueprints.kt` | 解锁可达性与预设管理：将新卡加入 `starterUnlockedCardIds`（1 行）或追加新学徒图谱 / 客厅模板 | 可选（解锁策略） |
| `app/src/main/java/com/oliverluo/sunmao/graph/SunMaoCatalogValidator.kt` | 纯 Kotlin 零依赖架构门禁，单测自动校验端口契约、参数边界、无环拓扑与解锁覆盖率 | 无需改动 |

### 三类强类型榫卯接口契约（`PortType`）

所有输入槽与输出榫头均严格绑定到 `PortTypes.kt` 中的 `PortType` 枚举：

| 枚举值 | UI 名称 / 3D 榫形 | 语义色 | 对应 `DataValue` 载荷 | 物理咬合规则 |
| --- | --- | --- | --- | --- |
| `PortType.TABLE` | 表格 · **方榫** | 金色 `#FFC53D` | `DataValue.Table` | 仅方榫 ↔ 方榫咬合，异形磁力弹开 |
| `PortType.IMAGE` | 图像 · **菱榫** | 紫晶 `#A070FF` | `DataValue.ImageVal` | 仅菱榫 ↔ 菱榫咬合，异形磁力弹开 |
| `PortType.NUMBER` | 数值 · **圆榫** | 青蓝 `#38BDF8` | `DataValue.NumberVal` | 仅圆榫 ↔ 圆榫咬合，异形磁力弹开 |

角色端口约束（`CardRole`）：
- `CardRole.SOURCE`：`inputPorts = emptyList()`，必须有 `outputType != null`；
- `CardRole.TRANSFORM`：`inputPorts.size in 1..2`，必须有 `outputType != null`；
- `CardRole.SINK`：`inputPorts.size in 1..2`，必须 `outputType = null`。

---

## 1. 极简实战：在 `CardCatalog.kt` 用 20 行代码新增「限幅」卡

打开 `app/src/main/java/com/oliverluo/sunmao/graph/CardCatalog.kt`，只需两步（总计 **20 行代码**）：

1. 在 `CardCatalog` 顶部的 `Transforms` 区域添加唯一常量 ID：
   ```kotlin
   const val XF_CLAMP = "xf_clamp"
   ```
2. 在 `CardCatalog.allDefinitions` 列表末尾追加一条 `CardDefinition`（以 **圆榫 → 圆榫** 数值限幅卡为例）：
   ```kotlin
   CardDefinition(
       id = XF_CLAMP,
       title = "限幅",                                 // 建议 1..4 字，保证空间卡面清晰
       role = CardRole.TRANSFORM,                     // SOURCE / TRANSFORM / SINK
       inputPorts = listOf(PortType.NUMBER),          // 左侧 3D 青蓝圆榫槽
       outputType = PortType.NUMBER,                  // 右侧 3D 青蓝圆榫头
       defaultParam = CardParam(
           key = "ceiling",
           labelZh = "上限",
           value = 80.0,
           min = 20.0,
           max = 200.0,
           step = 20.0,
       ),
       primaryTenonGroup = PortType.NUMBER,           // 自动归入工具箱「● 圆榫 · 数值」列
       evaluator = { inputs, state ->
           // 纯 Kotlin 无副作用求值：输入缺失或上游断连必须透传 DataValue.Stale
           val num = inputs.firstOrNull() as? DataValue.NumberVal
               ?: return@CardDefinition DataValue.Stale
           val clamped = round2(num.value.coerceIn(0.0, state.paramValue))
           num.copy(value = clamped, label = "限幅≤${state.paramValue.toInt()}", maxHint = state.paramValue)
       },
   ),
   ```

> **解锁可达性提示**：`SunMaoCatalogValidator` 会校验目录里的每一张卡片都可在学徒流程中解锁。若希望新卡开箱即用，只需在 `ApprenticeBlueprints.kt` 的 `starterUnlockedCardIds` 中补 1 行 `CardCatalog.XF_CLAMP`（或按第 2 节为它追加一套学徒图谱）。

完成以上编辑后，你会**自动免费获得**：
- **3D 物理榫卯**：`SunMao3DScene.bindSlotPorts()` 自动在左侧生成青蓝圆榫槽、右侧生成青蓝圆榫头；
- **类型强校验与防环**：`DataflowGraph` 自动允许 `旋钮/时钟/求和 → 限幅 → 噪点图/表盘/木琴`，并自动对 `记账表(方榫)` 或 `万花筒(菱榫)` 触发物理磁力弹开与猩红警示晕；
- **卡片交互与因果光波**：`SunMaoCardView` 自动渲染 50 sp 主数值读数、顶栏可点 `上限:80` 参数切换按钮，并在上游数值变化时沿增量求值拓扑依次亮起因果光波与 3D 光珠；
- **无损持久化与成果导出**：`SunMaoStateCodec` 与 `SunMaoExporter` 自动将新卡写入 JSON 快照与 Markdown 报告。

---

## 2. 进阶示例：异形双输入卡 + 新学徒图谱

《榫卯》同样原生支持 **异形双输入**（`inputPorts.size == 2` 且两个槽位类型不同）。以下示例在 `CardCatalog.kt` 中注册一张「**燕尾合档**」（`方榫 账表 + 圆榫 限额 → 方榫 账表`）：

```kotlin
CardDefinition(
    id = XF_DOVETAIL,
    title = "燕尾合档",
    role = CardRole.TRANSFORM,
    inputPorts = listOf(PortType.TABLE, PortType.NUMBER), // 异形双输入：上槽方榫、下槽圆榫
    outputType = PortType.TABLE,
    inputPortLabels = listOf("账表", "限额"),              // 双输入卡必须提供 2 个非空标签
    defaultParam = CardParam(
        key = "mode", labelZh = "模式", value = 0.0, min = 0.0, max = 1.0, step = 1.0,
        optionLabels = listOf("限额筛选", "等比压缩"),
    ),
    primaryTenonGroup = PortType.TABLE,
    evaluator = { inputs, _ ->
        val in0 = inputs.getOrNull(0) ?: DataValue.Empty
        val in1 = inputs.getOrNull(1) ?: DataValue.Empty
        if (in0 is DataValue.Stale || in1 is DataValue.Stale) return@CardDefinition DataValue.Stale
        val table = in0 as? DataValue.Table ?: return@CardDefinition DataValue.Stale
        val cap = (in1 as? DataValue.NumberVal)?.value ?: return@CardDefinition table
        val col = resolveValueColumn(table)
        val (kept, dropped) = table.rows.partition { parseNumeric(it[col]) <= cap }
        table.copy(rows = kept, filteredOutRows = dropped) // SunMaoCardView 自动渲染删除线筛除行
    },
)
```

配套在 `app/src/main/java/com/oliverluo/sunmao/graph/ApprenticeBlueprints.kt` 的 `blueprints` 末尾追加连续编号图谱（`index = blueprints.size + 1`）：

```kotlin
ApprenticeBlueprint(
    index = 13,
    id = "bp_13_dovetail_cap",
    titleZh = "燕尾合榫·预算限额",
    hintZh = "将「燕尾合档」双入槽分别接记账表方榫与旋钮圆榫，按限额筛出明细",
    taughtCardId = CardCatalog.XF_DOVETAIL,
    starterCards = listOf(
        BlueprintCardSpec("bp13_tbl", CardCatalog.SRC_TABLE, -0.44f, 0.18f, initialParam = 2.0),
        BlueprintCardSpec("bp13_dial", CardCatalog.SRC_DIAL, -0.44f, -0.08f, initialParam = 70.0),
        BlueprintCardSpec("bp13_rcpt", CardCatalog.SINK_RECEIPT, 0.38f, 0.05f),
    ),
    starterEdges = emptyList(),
    ghost = GhostTargetSpec(
        instanceId = "bp13_dovetail",
        definitionId = CardCatalog.XF_DOVETAIL,
        boardX = -0.02f,
        boardY = 0.05f,
        requiredEdges = listOf(
            BlueprintEdgeSpec("bp13_tbl", "bp13_dovetail", 0),
            BlueprintEdgeSpec("bp13_dial", "bp13_dovetail", 1),
            BlueprintEdgeSpec("bp13_dovetail", "bp13_rcpt", 0),
        ),
    ),
)
```

> 完整的可运行端到端验证范例已内置于 `app/src/test/java/com/oliverluo/sunmao/SunMaoCatalogValidatorTest.kt`（`inMemory19thCardAnd13thBlueprintDovetailPassWithoutRuntimeChanges`）。
> 空间坐标规范：单场景卡片数 `≤ 12`（`MAX_CARD_SLOTS`），推荐 `boardX ∈ [-0.90f, 0.90f]`、`boardY ∈ [-0.32f, 0.46f]`，卡片尺寸 `0.33 m × 0.26 m`，同排相邻卡中心距 `0.36 m`（30 mm 物理入榫缝）。

---

## 3. 运行自动化门禁与构建 APK

环境要求：**JDK 21** + **Android SDK Platform 35**（已导出 `ANDROID_HOME` 或在仓库根目录配置 `local.properties`：`sdk.dir=/path/to/Android/sdk`）。

### 一键运行全量 JVM 单元测试

```bash
./gradlew testDebugUnitTest
```

该命令会自动运行全套门禁校验（无需真机或模拟器，热运行 < 3 秒）：
- **`SunMaoCatalogValidatorTest`**：检查卡片 ID 唯一性、角色端口契约、参数合法性、图谱/模板无回环（Kahn 拓扑）、解锁可达性；
- **`SunMaoV2GraphTest`**：自动对扩展后的 `N×N` 卡片全矩阵验证所有合法连接与 `TypeMismatch` 排斥、10,000 次随机 DAG 压测、24 卡求值性能（`< 2 ms`）与 50/50 SHA-256 持久化往返；
- **`SunMaoHardeningTest`**：校验 54 视角展台铭牌与全部房间组件 3D 透视零遮挡、木琴三向同步、相邻物理入榫导管抑制、以及软限幅流式音频零削波。

### 构建 Debug / Release APK

```bash
./gradlew testDebugUnitTest assembleRelease
```

产物路径：`app/build/outputs/apk/release/app-release-unsigned.apk`（或已签名 Release APK）。

### ADB 快速拉起验证命令

```bash
# 1. 默认首屏（三卡实时榫卯精简演示：时钟 → 噪点图 → 万花筒 → 实时空间壁画）
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow lean

# 2. 三卡首屏一键折叠为六柱鲁班锁
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow lean_folded

# 3. 完整八卡实时 DAG 预设
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban

# 4. 八卡折叠鲁班锁 / 15 秒循环演示
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban_folded
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es roadshow luban_cycle

# 5. 验证新增学徒图谱（例如第 13 套图谱）
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es blueprint 13
```

---

## License

Released under the [MIT License](LICENSE).
