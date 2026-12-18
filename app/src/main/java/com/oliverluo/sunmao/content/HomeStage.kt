package com.oliverluo.sunmao.content

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.IntSize
import com.oliverluo.spatialkit.PanelRig
import com.oliverluo.spatialkit.SpatialTickSystem
import com.oliverluo.sunmao.graph.ApprenticeBlueprints
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.scene.CARD_HEIGHT_M
import com.oliverluo.sunmao.scene.CARD_WIDTH_M
import com.oliverluo.sunmao.scene.MAX_CARD_SLOTS
import com.oliverluo.sunmao.scene.PLINTH_NAMEPLATE_H
import com.oliverluo.sunmao.scene.PLINTH_NAMEPLATE_W
import com.oliverluo.sunmao.scene.SunMao3DScene
import com.oliverluo.sunmao.scene.SunMaoController
import com.oliverluo.sunmao.ui.DeskGaugeWidgetView
import com.oliverluo.sunmao.ui.GhostBlueprintView
import com.oliverluo.sunmao.ui.PlinthNameplateView
import com.oliverluo.sunmao.ui.ReceiptWidgetView
import com.oliverluo.sunmao.ui.SunMaoCardView
import com.oliverluo.sunmao.ui.SunMaoDockView
import com.oliverluo.sunmao.ui.ToolChestDrawerView
import com.oliverluo.sunmao.ui.WallPosterWidgetView
import com.oliverluo.sunmao.ui.WoodChimeWidgetView
import com.pico.spatial.core.ecs.AccessibilityComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.content.setAccessibilityActions
import com.pico.spatial.ui.foundation.dsl.registerSystem
import com.pico.spatial.ui.foundation.dsl.unregisterSystem
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter

private const val DOCK_ID = "sunmao_dock"
private const val DRAWER_ID = "tool_chest_drawer"
private const val GHOST_ID = "blueprint_ghost"
private const val WIDGET_POSTER_ID = "widget_wall_poster"
private const val WIDGET_GAUGE_ID = "widget_desk_gauge"
private const val WIDGET_RECEIPT_ID = "widget_receipt_strip"
private const val WIDGET_CHIME_ID = "widget_wood_chime"
private const val PLINTH_NAMEPLATE_ID = "plinth_nameplate"

private const val DOCK_W = 0.78f
private const val DOCK_H = 0.084f
private const val DOCK_SCALE = 1.24f
private const val DRAWER_W = 0.98f
private const val DRAWER_H = 0.56f
private const val POSTER_WIDGET_W = 0.36f
private const val POSTER_WIDGET_H = 0.30f
private const val GAUGE_WIDGET_W = 0.27f
private const val GAUGE_WIDGET_H = 0.25f
private const val RECEIPT_WIDGET_W = 0.30f
private const val RECEIPT_WIDGET_H = 0.29f
private const val CHIME_WIDGET_W = 0.30f
private const val CHIME_WIDGET_H = 0.22f
private const val NAMEPLATE_W = PLINTH_NAMEPLATE_W
private const val NAMEPLATE_H = PLINTH_NAMEPLATE_H

@Composable
fun HomeStage() {
    val density = LocalDensity.current
    val converter = LocalPhysicalLengthConverter.current
    val controller = remember { SunMaoController() }

    fun metersToIntSize(w: Float, h: Float): IntSize = with(density) {
        IntSize(
            width = converter.lengthToDp(w, LengthUnit.Meters).roundToPx(),
            height = converter.lengthToDp(h, LengthUnit.Meters).roundToPx(),
        )
    }

    val cardSizePx = remember(density, converter) { metersToIntSize(CARD_WIDTH_M, CARD_HEIGHT_M) }
    val dockSizePx = remember(density, converter) { metersToIntSize(DOCK_W, DOCK_H) }
    val drawerSizePx = remember(density, converter) { metersToIntSize(DRAWER_W, DRAWER_H) }
    val posterSizePx = remember(density, converter) { metersToIntSize(POSTER_WIDGET_W, POSTER_WIDGET_H) }
    val gaugeSizePx = remember(density, converter) { metersToIntSize(GAUGE_WIDGET_W, GAUGE_WIDGET_H) }
    val receiptSizePx = remember(density, converter) { metersToIntSize(RECEIPT_WIDGET_W, RECEIPT_WIDGET_H) }
    val chimeSizePx = remember(density, converter) { metersToIntSize(CHIME_WIDGET_W, CHIME_WIDGET_H) }
    val nameplateSizePx = remember(density, converter) { metersToIntSize(NAMEPLATE_W, NAMEPLATE_H) }

    val glassStyle = remember { PanelRig.defaultGlassStyle(cornerRadiusDp = 24) }
    val dockStyle = remember { PanelRig.defaultGlassStyle(cornerRadiusDp = 22) }
    val drawerStyle = remember { PanelRig.defaultGlassStyle(cornerRadiusDp = 26) }
    val receiptStyle = remember { PanelRig.defaultGlassStyle(cornerRadiusDp = 0) }
    val plaqueStyle = remember { PanelRig.defaultGlassStyle(cornerRadiusDp = 14) }

    DisposableEffect(controller) {
        registerSystem<SpatialTickSystem>()
        onDispose {
            unregisterSystem<SpatialTickSystem>()
            controller.detachScene()
        }
    }

    SpatialView(
        modifier = Modifier.fillMaxSize(),
        attachments = {
            for (slotIdx in 0 until MAX_CARD_SLOTS) {
                AttachmentPanel(
                    id = SunMao3DScene.slotId(slotIdx),
                    style = glassStyle,
                    size = cardSizePx,
                ) {
                    SunMaoCardView(
                        state = controller.slotStates[slotIdx].value,
                        onDragStart = { controller.beginDrag(slotIdx) },
                        onDragMeters = { dx, dy -> controller.dragCardByMeters(slotIdx, dx, dy) },
                        onDragEnd = { controller.endDrag(slotIdx) },
                        onCycleParam = { controller.cycleCardParam(slotIdx) },
                        onAdjustDial = { delta -> controller.adjustDial(slotIdx, delta) },
                        onToggleTimer = { controller.toggleTimerRunning(slotIdx) },
                        onResetTimer = { controller.resetTimer(slotIdx) },
                        onAdjustTableRow = { rowIdx, delta -> controller.adjustTableRow(slotIdx, rowIdx, delta) },
                    )
                }
            }

            AttachmentPanel(id = DOCK_ID, style = dockStyle, size = dockSizePx) {
                SunMaoDockView(
                    state = controller.dockState.value,
                    onToggleDrawer = controller::toggleToolChestDrawer,
                    onTogglePreset = controller::toggleLeanOrEightCardPreset,
                    onNextBlueprint = controller::nextBlueprint,
                    onToggleLuBanLock = { controller.toggleLuBanLock() },
                    onSaveCompoundBlock = { controller.saveCurrentLuBanAsCompoundBlock() },
                    onToggleLuBanCycle = controller::toggleLuBanCycle,
                    onToggleUnlockAll = controller::toggleUnlockAllMode,
                    onExportWorkshop = { controller.exportWorkshop() },
                    onReset = controller::resetWorkbench,
                )
            }

            AttachmentPanel(id = DRAWER_ID, style = drawerStyle, size = drawerSizePx) {
                ToolChestDrawerView(
                    state = controller.drawerState.value,
                    onSpawnCard = controller::spawnFromDrawer,
                    onSpawnCompoundCard = controller::spawnCompoundCardFromDrawer,
                    onSelectBlueprint = { idx -> controller.loadBlueprint(idx, persist = true) },
                    onLoadTemplate = controller::loadLivingRoomTemplate,
                    onLoadEightCardDag = { controller.loadLuBanRoadshow(autoFold = false) },
                    onLaunchLuBanCycle = controller::startLuBanCycle,
                    onClose = { controller.setDrawerOpen(false) },
                )
            }

            AttachmentPanel(id = GHOST_ID, style = drawerStyle, size = cardSizePx) {
                GhostBlueprintView(
                    state = controller.ghostState.value,
                    onSeatGhost = controller::seatGhostBlueprintCard,
                )
            }

            AttachmentPanel(id = WIDGET_POSTER_ID, style = glassStyle, size = posterSizePx) {
                WallPosterWidgetView(state = controller.wallPosterState.value)
            }

            AttachmentPanel(id = WIDGET_GAUGE_ID, style = glassStyle, size = gaugeSizePx) {
                DeskGaugeWidgetView(state = controller.deskGaugeState.value)
            }

            AttachmentPanel(id = WIDGET_RECEIPT_ID, style = receiptStyle, size = receiptSizePx) {
                ReceiptWidgetView(state = controller.receiptWidgetState.value)
            }

            AttachmentPanel(id = WIDGET_CHIME_ID, style = glassStyle, size = chimeSizePx) {
                WoodChimeWidgetView(state = controller.woodChimeState.value)
            }

            AttachmentPanel(id = PLINTH_NAMEPLATE_ID, style = plaqueStyle, size = nameplateSizePx) {
                PlinthNameplateView(state = controller.plinthNameplateState.value)
            }
        },
        initial = { content, attachments ->
            val root = Entity().apply { setName("SunMaoRoot") }
            content.addEntity(root)

            attachments.entity(DOCK_ID)?.apply {
                setName("SunMaoDock")
                components.get<TransformComponent>()?.apply {
                    if (com.oliverluo.sunmao.platform.LaunchCommandBus.hideHudFlag) {
                        position = Vector3(0f, -50f, 0f)
                        scaleVector = Vector3(0.0001f, 0.0001f, 1f)
                    } else {
                        position = Vector3(0f, 1.11f, -1.02f)
                        eulerAngles = EulerAngles(-16f, 0f, 0f)
                        scaleVector = Vector3(DOCK_SCALE, DOCK_SCALE, 1f)
                    }
                }
                components.set(AccessibilityComponent("榫卯控制坞", "工具箱、学徒图谱、鲁班锁与成果导出"))
                root.addChild(this)
                content.setAccessibilityActions(this, semanticId = "sunmao.dock") {
                    customActions = listOf(
                        CustomAccessibilityAction("打开工具箱") {
                            controller.toggleToolChestDrawer()
                            true
                        },
                        CustomAccessibilityAction("下一张图谱") {
                            controller.nextBlueprint()
                            true
                        },
                        CustomAccessibilityAction("完成当前图谱") {
                            controller.seatGhostBlueprintCard()
                            true
                        },
                        CustomAccessibilityAction("加载三卡精简首屏") {
                            controller.loadLeanShowcase(autoFold = false)
                            true
                        },
                        CustomAccessibilityAction("切换八卡实时DAG") {
                            controller.toggleLeanOrEightCardPreset()
                            true
                        },
                        CustomAccessibilityAction("加载鲁班锁演示") {
                            controller.loadLuBanRoadshow(autoFold = false)
                            true
                        },
                        CustomAccessibilityAction("折叠或拆开鲁班锁") {
                            controller.toggleLuBanLock()
                            true
                        },
                        CustomAccessibilityAction("保存为可复用鲁班块") {
                            controller.saveCurrentLuBanAsCompoundBlock()
                            true
                        },
                        CustomAccessibilityAction("启停鲁班循环演示") {
                            controller.toggleLuBanCycle()
                            true
                        },
                        CustomAccessibilityAction("加载个人预算仪") {
                            controller.loadLivingRoomTemplate(ApprenticeBlueprints.TEMPLATE_BUDGET_ID)
                            true
                        },
                        CustomAccessibilityAction("加载番茄专注氛围台") {
                            controller.loadLivingRoomTemplate(ApprenticeBlueprints.TEMPLATE_POMODORO_ID)
                            true
                        },
                        CustomAccessibilityAction("切换自由解锁") {
                            controller.toggleUnlockAllMode()
                            true
                        },
                        CustomAccessibilityAction("触发类型排斥") {
                            controller.triggerRepulsionDemo()
                            true
                        },
                        CustomAccessibilityAction("导出成果") {
                            controller.exportWorkshop()
                            true
                        },
                        CustomAccessibilityAction("重置工坊") {
                            controller.resetWorkbench()
                            true
                        },
                    )
                }
            }

            val drawer = attachments.entity(DRAWER_ID)?.apply {
                setName("ToolChestDrawer")
                components.get<TransformComponent>()?.apply {
                    position = Vector3(0f, 1.50f, -0.98f)
                    eulerAngles = EulerAngles(-8f, 0f, 0f)
                }
                components.set(AccessibilityComponent("木工工具箱", "按方榫菱榫圆榫分类的${CardCatalog.allDefinitions.size}张卡片"))
                enabled = false
                root.addChild(this)
            }

            val ghost = attachments.entity(GHOST_ID)?.apply {
                setName("BlueprintGhostOutline")
                components.set(AccessibilityComponent("图谱幽灵框", "引导放置目标榫卯卡片"))
                enabled = false
                root.addChild(this)
            }

            val posterWidget = attachments.entity(WIDGET_POSTER_ID)?.apply {
                setName("RoomWallPoster")
                components.set(AccessibilityComponent("空间壁画", "实时联动的墙面生成海报"))
                enabled = false
                root.addChild(this)
            }

            val gaugeWidget = attachments.entity(WIDGET_GAUGE_ID)?.apply {
                setName("RoomDeskGauge")
                components.set(AccessibilityComponent("桌面表盘", "实时数值仪表"))
                enabled = false
                root.addChild(this)
            }

            val receiptWidget = attachments.entity(WIDGET_RECEIPT_ID)?.apply {
                setName("RoomReceiptStrip")
                components.set(AccessibilityComponent("小票机", "可打印热敏小票"))
                enabled = false
                root.addChild(this)
            }

            val chimeWidget = attachments.entity(WIDGET_CHIME_ID)?.apply {
                setName("RoomWoodChime")
                components.set(AccessibilityComponent("木琴", "五声音阶木质共鸣条"))
                enabled = false
                root.addChild(this)
            }

            val plinthNameplate = attachments.entity(PLINTH_NAMEPLATE_ID)?.apply {
                setName("PlinthBrassNameplate")
                components.set(AccessibilityComponent("鲁班锁黄铜铭牌", "鲁班锁展台运行铭牌"))
                enabled = false
                root.addChild(this)
            }

            val slotPanels = (0 until MAX_CARD_SLOTS).mapNotNull { idx ->
                attachments.entity(SunMao3DScene.slotId(idx))
            }
            controller.attachScene(
                root = root,
                content = content,
                panels = slotPanels,
                drawer = drawer,
                ghost = ghost,
                wallPoster = posterWidget,
                deskGauge = gaugeWidget,
                receiptWidget = receiptWidget,
                woodChime = chimeWidget,
                plinthNameplate = plinthNameplate,
            )
        },
    )
}
