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
import com.oliverluo.sunmao.graph.CardCatalog
import com.oliverluo.sunmao.scene.CARD_HEIGHT_M
import com.oliverluo.sunmao.scene.CARD_WIDTH_M
import com.oliverluo.sunmao.scene.MAX_CARD_SLOTS
import com.oliverluo.sunmao.scene.SunMao3DScene
import com.oliverluo.sunmao.scene.SunMaoController
import com.oliverluo.sunmao.ui.HeroWallPosterView
import com.oliverluo.sunmao.ui.PrintedThermalReceiptView
import com.oliverluo.sunmao.ui.SunMaoCardView
import com.oliverluo.sunmao.ui.SunMaoDockView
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

private const val DOCK_ATTACHMENT_ID = "sunmao_dock"
private const val WALL_POSTER_ATTACHMENT_ID = "hero_wall_poster"
private const val RECEIPT_STRIP_ATTACHMENT_ID = "hero_receipt_strip"

private const val DOCK_WIDTH_M = 0.78f
private const val DOCK_HEIGHT_M = 0.118f
private const val WALL_POSTER_BASE_W = 0.36f
private const val WALL_POSTER_BASE_H = 0.30f
private const val RECEIPT_STRIP_W = 0.28f
private const val RECEIPT_STRIP_H = 0.24f

@Composable
fun HomeStage() {
    val density = LocalDensity.current
    val converter = LocalPhysicalLengthConverter.current
    val controller = remember { SunMaoController() }

    val cardSizePx = remember(density, converter) {
        with(density) {
            IntSize(
                width = converter.lengthToDp(CARD_WIDTH_M, LengthUnit.Meters).roundToPx(),
                height = converter.lengthToDp(CARD_HEIGHT_M, LengthUnit.Meters).roundToPx(),
            )
        }
    }
    val dockSizePx = remember(density, converter) {
        with(density) {
            IntSize(
                width = converter.lengthToDp(DOCK_WIDTH_M, LengthUnit.Meters).roundToPx(),
                height = converter.lengthToDp(DOCK_HEIGHT_M, LengthUnit.Meters).roundToPx(),
            )
        }
    }
    val wallPosterSizePx = remember(density, converter) {
        with(density) {
            IntSize(
                width = converter.lengthToDp(WALL_POSTER_BASE_W, LengthUnit.Meters).roundToPx(),
                height = converter.lengthToDp(WALL_POSTER_BASE_H, LengthUnit.Meters).roundToPx(),
            )
        }
    }
    val receiptStripSizePx = remember(density, converter) {
        with(density) {
            IntSize(
                width = converter.lengthToDp(RECEIPT_STRIP_W, LengthUnit.Meters).roundToPx(),
                height = converter.lengthToDp(RECEIPT_STRIP_H, LengthUnit.Meters).roundToPx(),
            )
        }
    }

    val glassStyle = remember { PanelRig.defaultGlassStyle(cornerRadiusDp = 28) }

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
                    )
                }
            }

            AttachmentPanel(
                id = DOCK_ATTACHMENT_ID,
                style = glassStyle,
                size = dockSizePx,
            ) {
                SunMaoDockView(
                    state = controller.dockState.value,
                    onSelectRecipe = controller::loadRecipe,
                    onToggleFold = controller::toggleFoldOrUnfold,
                    onToggleHeroArtifact = controller::toggleHeroArtifactOutput,
                    onSpawnCard = controller::spawnCatalogCard,
                    onSpawnFoldedCard = controller::spawnSavedFoldedCard,
                    onReset = controller::resetCurrentRecipe,
                )
            }

            AttachmentPanel(
                id = WALL_POSTER_ATTACHMENT_ID,
                style = glassStyle,
                size = wallPosterSizePx,
            ) {
                HeroWallPosterView(state = controller.wallPosterState.value)
            }

            AttachmentPanel(
                id = RECEIPT_STRIP_ATTACHMENT_ID,
                style = glassStyle,
                size = receiptStripSizePx,
            ) {
                PrintedThermalReceiptView(state = controller.receiptStripState.value)
            }
        },
        initial = { content, attachments ->
            val root = Entity().apply { setName("SunMaoRoot") }
            content.addEntity(root)

            // Raised compact consumer dock (y = 1.15m, z = -1.06m, pitch = -15°, width = 0.78m)
            // Keeps QA detach & repulsion triggers strictly inside Accessibility CustomActions!
            attachments.entity(DOCK_ATTACHMENT_ID)?.apply {
                setName("SunMaoDock")
                components.get<TransformComponent>()?.apply {
                    position = Vector3(0f, 1.175f, -1.04f)
                    eulerAngles = EulerAngles(-15f, 0f, 0f)
                }
                components.set(AccessibilityComponent("榫卯控制坞", "配方切换、折叠与终点出货"))
                root.addChild(this)
                content.setAccessibilityActions(this, semanticId = "sunmao.dock") {
                    customActions = listOf(
                        CustomAccessibilityAction("配方3·海报") {
                            controller.loadRecipe(CardCatalog.RECIPE_POSTER)
                            true
                        },
                        CustomAccessibilityAction("配方1·小票") {
                            controller.loadRecipe(CardCatalog.RECIPE_RECEIPT)
                            true
                        },
                        CustomAccessibilityAction("配方2·预算") {
                            controller.loadRecipe(CardCatalog.RECIPE_BUDGET)
                            true
                        },
                        CustomAccessibilityAction("折叠或展开") {
                            controller.toggleFoldOrUnfold()
                            true
                        },
                        CustomAccessibilityAction("抽离或吸回中卡") {
                            controller.toggleDetachMiddleDemo()
                            true
                        },
                        CustomAccessibilityAction("触发类型排斥") {
                            controller.triggerRepulsionDemo()
                            true
                        },
                        CustomAccessibilityAction("贴墙展出或收回") {
                            controller.toggleHeroArtifactOutput()
                            true
                        },
                        CustomAccessibilityAction("重置") {
                            controller.resetCurrentRecipe()
                            true
                        },
                    )
                }
            }

            val wallPoster = attachments.entity(WALL_POSTER_ATTACHMENT_ID)?.apply {
                setName("HeroWallPoster")
                enabled = false
                components.set(AccessibilityComponent("墙面展出海报", "翡翠万花空间海报"))
                root.addChild(this)
            }

            val receiptStrip = attachments.entity(RECEIPT_STRIP_ATTACHMENT_ID)?.apply {
                setName("HeroThermalReceipt")
                enabled = false
                components.set(AccessibilityComponent("吐出热敏小票", "实付结账小票"))
                root.addChild(this)
            }

            val slotPanels = (0 until MAX_CARD_SLOTS).mapNotNull { idx ->
                attachments.entity(SunMao3DScene.slotId(idx))
            }
            controller.attachScene(root, content, slotPanels, wallPoster, receiptStrip)
        },
    )
}
