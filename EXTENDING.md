# 10 分钟新增一张榫卯卡 / 一套新蓝图 · Extending SunMao

> 本指南面向希望基于《榫卯》(SunMao) 二次开发的贡献者。所有运行时与 UI 计数均动态读取 `CardCatalog.allDefinitions.size` 与 `ApprenticeBlueprints.blueprints.size`，**新增第 19 张卡或第 13 套蓝图无需改动任何控制器、UI 或 3D 渲染代码**。

---

## 0. 前置环境检查（1 分钟）

- **JDK 21**（`java -version`）+ **Android SDK Platform 35**；
- 确认环境变量 `ANDROID_HOME` 已导出，或在仓库根目录创建 `local.properties` 写入：
  ```properties
  sdk.dir=/path/to/Android/sdk
  ```
- 运行基线测试确认环境健康（冷启动约 10–30 s，热运行 < 3 s）：
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```

---

## 1. 在 `CardCatalog.kt` 注册新榫卯卡（3 分钟）

打开 `app/src/main/java/com/oliverluo/sunmao/graph/CardCatalog.kt`：

1. 在 `CardCatalog` 顶部添加唯一 ID 常量（例如 `const val XF_DOVETAIL = "xf_dovetail"`）；
2. 在 `allDefinitions` 末尾追加一张 `CardDefinition`。引擎和 3D 场景会自动处理以下能力：
   - **异形双输入开箱即用**：`inputPorts` 支持 0..2 个任意组合的 `PortType`（`TABLE` 方榫 / `IMAGE` 菱形斜榫 / `NUMBER` 圆榫），`SunMao3DScene.bindSlotPorts` 会自动挂载对应 3D 凹凸榫头；
   - **工具箱自动归类**：按 `primaryTenonGroup` 自动出现在三列木工工具箱的对应列，计数自动刷新；
   - **筛选删除线视图自动适配**：任何返回 `DataValue.Table` 且 `filteredOutRows.isNotEmpty()` 的新卡，`SunMaoCardView` 会自动渲染保留行 + 筛除删除线行。

示例——新增第 19 号异形双输入卡「**燕尾合档**」（`方榫 账表 + 圆榫 限额 → 方榫 账表`）：

```kotlin
CardDefinition(
    id = XF_DOVETAIL,
    title = "燕尾合档",                                      // 建议 1..4 字，保证空间卡面清晰
    role = CardRole.TRANSFORM,                              // SOURCE / TRANSFORM / SINK
    inputPorts = listOf(PortType.TABLE, PortType.NUMBER),   // 支持同形或异形双输入
    outputType = PortType.TABLE,
    inputPortLabels = listOf("账表", "限额"),                 // 双输入必须提供 2 个非空标签
    defaultParam = CardParam(
        key = "mode",
        labelZh = "模式",
        value = 0.0,
        min = 0.0,
        max = 1.0,
        step = 1.0,
        optionLabels = listOf("限额筛选", "等比压缩"),
    ),
    primaryTenonGroup = PortType.TABLE,                     // 工具箱归属列
    evaluator = { inputs, state ->
        // 纯 Kotlin 无副作用求值：任意输入为 Stale 必须透传 DataValue.Stale
        val in0 = inputs.getOrNull(0) ?: DataValue.Empty
        val in1 = inputs.getOrNull(1) ?: DataValue.Empty
        if (in0 is DataValue.Stale || in1 is DataValue.Stale) {
            return@CardDefinition DataValue.Stale
        }
        val table = in0 as? DataValue.Table ?: return@CardDefinition DataValue.Stale
        val cap = (in1 as? DataValue.NumberVal)?.value ?: return@CardDefinition table
        val col = resolveValueColumn(table)
        val (kept, dropped) = table.rows.partition { parseNumeric(it[col]) <= cap }
        table.copy(rows = kept, filteredOutRows = dropped)
    },
)
```

---

## 2. 在 `ApprenticeBlueprints.kt` 追加新图谱或客厅模板（2 分钟）

打开 `app/src/main/java/com/oliverluo/sunmao/graph/ApprenticeBlueprints.kt`：

- **追加学徒图谱**：在 `blueprints` 列表末尾追加连续编号（`index = blueprints.size + 1`）的 `ApprenticeBlueprint`，将 `taughtCardId` 设为新卡 ID（若希望默认解锁，也可加入 `starterUnlockedCardIds`）：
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
- **追加一键客厅模板**：在 `livingRoomTemplates` 追加 `LivingRoomTemplate`，并通过 `LaunchCommandBus` 或 `ToolChestDrawerView` 唤起。
- **空间坐标与容量边界**：
  - 单场景卡片数 `≤ 12`（`MAX_CARD_SLOTS`）；
  - 推荐坐标范围：`boardX ∈ [-0.90f, 0.90f]`、`boardY ∈ [-0.32f, 0.46f]`。

---

## 3. 用 `SunMaoCatalogValidator` 校验并一键构建 APK（2 分钟）

仓库内置纯 Kotlin 零依赖校验器 `SunMaoCatalogValidator`（`app/src/main/java/com/oliverluo/sunmao/graph/SunMaoCatalogValidator.kt`），会在单测中自动检查：

| 校验维度 | 强制规则 |
| --- | --- |
| 卡片契约 | `id` 非空且全局唯一；`title` 非空（建议 1..4 字）；`inputPorts.size ∈ 0..2`；双入卡必须有 2 个非空 `inputPortLabels` |
| 角色端口约束 | `SOURCE`：0 入 + 有出；`TRANSFORM`：1..2 入 + 有出；`SINK`：1..2 入 + 无出 |
| 参数合法性 | `CardParam` 数值有限、`min <= value <= max`、`step > 0`、`key`/`labelZh`/`optionLabels` 非空 |
| 图谱与模板拓扑 | `index` 从 1 连续递增；`instanceId` 唯一；无类型不匹配、无越界槽位、**严格无有向回环（Kahn 拓扑校验）**；单图 ≤ 12 卡；幽灵入榫前未通关、入榫后必通关 |
| 解锁可达性 | `starterUnlockedCardIds ∪ {bp.taughtCardId}` 覆盖目录中的每一张卡片 |

> 参考范例见 `app/src/test/java/com/oliverluo/sunmao/SunMaoCatalogValidatorTest.kt`，其中已内置完整的内存态「第 19 卡 `xf_dovetail` + 第 13 图谱 `bp_13_dovetail_cap`」端到端验证测试。

运行全量单测与构建 Debug / Release APK：

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

产物位置：
- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`
- Release APK：`app/build/outputs/apk/release/app-release-unsigned.apk`（或已签名 Release 包）

可通过 ADB 直接启动验证新增图谱（例如第 13 套图谱）：
```bash
adb shell am start -n com.oliverluo.sunmao/.platform.LaunchActivity --ez clear_save true --es blueprint 13
```

---

## License

Released under the [MIT License](LICENSE).
