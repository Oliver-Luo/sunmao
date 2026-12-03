package com.oliverluo.sunmao.scene

import com.oliverluo.spatialkit.BoardSpec
import com.oliverluo.spatialkit.EntityPool
import com.oliverluo.spatialkit.PanelRig
import com.oliverluo.spatialkit.SpatialProbe
import com.oliverluo.sunmao.graph.GraphEdge
import com.oliverluo.sunmao.graph.PortType
import com.pico.spatial.core.ecs.AccessibilityComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

const val CARD_WIDTH_M: Float = 0.27f
const val CARD_HEIGHT_M: Float = 0.21f
const val MAX_CARD_SLOTS: Int = 12
const val CONDUIT_POOL_CAPACITY: Int = 16
const val PULSE_BEAD_POOL_CAPACITY: Int = 16
const val TWO_INPUT_SLOT_OFFSET_Y: Float = 0.048f
const val LUBAN_HERO_SCALE: Float = 2.6f
private const val LUBAN_ARC_SEGMENTS: Int = 10
private const val LUBAN_ARC_PULSES: Int = 4

/**
 * Zero-allocation 3D spatial joinery, DAG wire conduits, and palm-sized Lu Ban Lock renderer.
 * Every 3D entity is pre-allocated once during attachToScene() — zero allocations during drag,
 * snap, evaluation pulse, or Lu Ban Lock folding/unfolding.
 *
 * Three unmistakable sculpted wood/metal tenon shapes:
 * - TABLE  = Gold Square Tenon & Recessed U-Notch Mortise (#FFC53D)
 * - IMAGE  = Amethyst Diamond Tenon & V-Chevron Mortise (#A070FF)
 * - NUMBER = Cyan Round Dowel Tenon & Ring Socket (#38BDF8)
 */
class SunMao3DScene(
    private val board: BoardSpec,
) {
    private class SlotConnectors(
        val leftSlot0Root: Entity,
        val leftSlot1Root: Entity,
        val rightRoot: Entity,
        val leftSlot0ByType: Map<PortType, Entity>,
        val leftSlot1ByType: Map<PortType, Entity>,
        val rightByType: Map<PortType, Entity>,
        val leftCrimsonHalo: Entity,
        val rightCrimsonHalo: Entity,
        var mismatchLeftTimer: Float = 0f,
        var mismatchRightTimer: Float = 0f,
        var isStaleSocket: Boolean = false,
        var isTwoInput: Boolean = false,
        var rightInterlockSlide: Float = 0f,
    )

    private class LuBanBurrRig(
        val root: Entity,
        val shadowRoot: Entity,
        val xPairA: Entity,
        val xPairB: Entity,
        val yPairA: Entity,
        val yPairB: Entity,
        val zPairA: Entity,
        val zPairB: Entity,
        val heartCore: Entity,
    )

    private var rootEntity: Entity? = null
    private val slotConnectors = arrayOfNulls<SlotConnectors>(MAX_CARD_SLOTS)
    private var conduitPool: EntityPool? = null
    private var pulseBeadPool: EntityPool? = null
    private var luBanRig: LuBanBurrRig? = null

    // Shared runtime-swapped luminous materials; closed in dispose()
    private val activeTypeMaterials = HashMap<PortType, UnlitMaterial>()
    private val activeConduits = ArrayList<Entity>(CONDUIT_POOL_CAPACITY)
    private val activePulseBeads = ArrayList<Entity>(PULSE_BEAD_POOL_CAPACITY)

    private var elapsedTime: Float = 0f
    private var pulsePhase: Float = 0f
    private var lockHeartPulse: Float = 0f
    private var lastWatermarkCount: Int = -1

    fun attachToScene(root: Entity, slotEntities: List<Entity>): Entity {
        rootEntity = root
        val halfW = CARD_WIDTH_M * 0.5f

        // ---- Sculpted Wood & Metallic Joinery Meshes (closed immediately after building) ----
        // TABLE: Square Golden Tenon + Recessed U-Notch Mortise
        val tableFlangeMesh = MeshResource.createBox(Vector3(0.012f, 0.082f, 0.022f), cornerRadius = 0.003f)
        val tableTenonMesh = MeshResource.createBox(Vector3(0.036f, 0.044f, 0.022f), cornerRadius = 0.004f)
        val tableInlayMesh = MeshResource.createBox(Vector3(0.028f, 0.016f, 0.025f), cornerRadius = 0.002f)
        val tableJawMesh = MeshResource.createBox(Vector3(0.032f, 0.020f, 0.022f), cornerRadius = 0.003f)
        val tableRecessMesh = MeshResource.createBox(Vector3(0.014f, 0.052f, 0.016f), cornerRadius = 0.002f)

        // IMAGE: Amethyst Diamond Tenon + Recessed V-Chevron Mortise
        val imageDiamondMesh = MeshResource.createBox(Vector3(0.038f, 0.038f, 0.022f), cornerRadius = 0.004f)
        val imageCoreMesh = MeshResource.createBox(Vector3(0.020f, 0.020f, 0.026f), cornerRadius = 0.002f)
        val imageJawWingMesh = MeshResource.createBox(Vector3(0.036f, 0.014f, 0.022f), cornerRadius = 0.003f)
        val imagePocketMesh = MeshResource.createBox(Vector3(0.020f, 0.020f, 0.016f), cornerRadius = 0.002f)

        // NUMBER: Cyan Round Dowel Tenon + Sculpted Ring Socket
        val numberBallMesh = MeshResource.createSphere(0.021f)
        val numberStemMesh = MeshResource.createCylinder(0.022f, 0.009f)
        val numberBeltMesh = MeshResource.createTorus(0.018f, 0.004f)
        val numberSocketRingMesh = MeshResource.createTorus(0.024f, 0.008f)
        val numberSocketWellMesh = MeshResource.createCylinder(0.014f, 0.018f)

        // Crimson (#FF5A4D) Stale / Repulsion Halo
        val crimsonRingMesh = MeshResource.createTorus(0.028f, 0.0065f)
        val crimsonCoreMesh = MeshResource.createSphere(0.015f)

        // ---- Hardwood + Brushed Metallic PBR Materials ----
        val obsidianRecessMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.055f, 0.067f, 0.086f, 1.0f))
            setRoughness(0.55f)
            setMetallic(0.20f)
        }
        val crimsonMat = UnlitMaterial.create().apply {
            setBaseColor(Color4(1.0f, 0.353f, 0.302f, 1.0f))
        }
        val pbrMats = PortType.entries.associateWith { pt ->
            PhysicallyBasedMaterial.create().apply {
                setBaseColor(Color4(pt.r, pt.g, pt.b, 1.0f))
                setEmissiveColor(
                    Color4(
                        (pt.r * 0.72f).coerceAtMost(1f),
                        (pt.g * 0.72f).coerceAtMost(1f),
                        (pt.b * 0.72f).coerceAtMost(1f),
                        1.0f,
                    )
                )
                setRoughness(0.24f)
                setMetallic(0.72f)
            }
        }
        val coreGlowMats = PortType.entries.associateWith { pt ->
            UnlitMaterial.create().apply {
                setBaseColor(
                    Color4(
                        (pt.r + 0.25f).coerceAtMost(1f),
                        (pt.g + 0.25f).coerceAtMost(1f),
                        (pt.b + 0.25f).coerceAtMost(1f),
                        1.0f,
                    )
                )
            }
        }

        fun buildLeftMortises(prefix: String, parent: Entity): Map<PortType, Entity> {
            val map = HashMap<PortType, Entity>()

            // TABLE U-Notch
            val tableMat = pbrMats.getValue(PortType.TABLE)
            val tableCore = coreGlowMats.getValue(PortType.TABLE)
            val tableLeft = Entity().apply {
                setName("${prefix}_TABLE")
                enabled = false
                addChild(ModelEntity(tableRecessMesh, obsidianRecessMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(-0.004f, 0f, -0.002f)
                })
                addChild(ModelEntity(tableJawMesh, tableMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(-0.013f, 0.034f, 0f)
                })
                addChild(ModelEntity(tableJawMesh, tableMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(-0.013f, -0.034f, 0f)
                })
                addChild(ModelEntity(tableInlayMesh, tableCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.015f, 0.034f, 0.002f)
                        scaleVector = Vector3(0.8f, 0.35f, 0.9f)
                    }
                })
                addChild(ModelEntity(tableInlayMesh, tableCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.015f, -0.034f, 0.002f)
                        scaleVector = Vector3(0.8f, 0.35f, 0.9f)
                    }
                })
            }
            parent.addChild(tableLeft)
            map[PortType.TABLE] = tableLeft

            // IMAGE V-Chevron
            val imgMat = pbrMats.getValue(PortType.IMAGE)
            val imgCore = coreGlowMats.getValue(PortType.IMAGE)
            val imgLeft = Entity().apply {
                setName("${prefix}_IMAGE")
                enabled = false
                addChild(ModelEntity(imagePocketMesh, obsidianRecessMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.004f, 0f, -0.002f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                    }
                })
                addChild(ModelEntity(imageJawWingMesh, imgMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.013f, 0.020f, 0f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                    }
                })
                addChild(ModelEntity(imageJawWingMesh, imgMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.013f, -0.020f, 0f)
                        eulerAngles = EulerAngles(0f, 0f, -45f)
                    }
                })
                addChild(ModelEntity(imageCoreMesh, imgCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.016f, 0.021f, 0.002f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                        scaleVector = Vector3(0.75f, 0.32f, 0.9f)
                    }
                })
                addChild(ModelEntity(imageCoreMesh, imgCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.016f, -0.021f, 0.002f)
                        eulerAngles = EulerAngles(0f, 0f, -45f)
                        scaleVector = Vector3(0.75f, 0.32f, 0.9f)
                    }
                })
            }
            parent.addChild(imgLeft)
            map[PortType.IMAGE] = imgLeft

            // NUMBER Round Ring Socket
            val numMat = pbrMats.getValue(PortType.NUMBER)
            val numCore = coreGlowMats.getValue(PortType.NUMBER)
            val numLeft = Entity().apply {
                setName("${prefix}_NUMBER")
                enabled = false
                addChild(ModelEntity(numberSocketWellMesh, obsidianRecessMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.011f, 0f, -0.002f)
                        eulerAngles = EulerAngles(90f, 0f, 0f)
                    }
                })
                addChild(ModelEntity(numberSocketRingMesh, numMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.013f, 0f, 0.002f)
                        eulerAngles = EulerAngles(0f, 18f, 0f)
                    }
                })
                addChild(ModelEntity(numberBeltMesh, numCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.013f, 0f, 0.007f)
                        eulerAngles = EulerAngles(0f, 18f, 0f)
                        scaleVector = Vector3(1.20f, 1.20f, 1f)
                    }
                })
            }
            parent.addChild(numLeft)
            map[PortType.NUMBER] = numLeft
            return map
        }

        for (slotIdx in 0 until minOf(MAX_CARD_SLOTS, slotEntities.size)) {
            val panelEntity = slotEntities[slotIdx]
            val leftSlot0Root = Entity().apply {
                setName("Slot${slotIdx}_LeftMortise0")
                components.get<TransformComponent>()?.position = Vector3(-halfW, 0f, 0.006f)
            }
            val leftSlot1Root = Entity().apply {
                setName("Slot${slotIdx}_LeftMortise1")
                components.get<TransformComponent>()?.position = Vector3(-halfW, -TWO_INPUT_SLOT_OFFSET_Y, 0.006f)
                enabled = false
            }
            val rightRoot = Entity().apply {
                setName("Slot${slotIdx}_RightTenon")
                components.get<TransformComponent>()?.position = Vector3(halfW, 0f, 0.006f)
            }
            panelEntity.addChild(leftSlot0Root)
            panelEntity.addChild(leftSlot1Root)
            panelEntity.addChild(rightRoot)

            val left0Map = buildLeftMortises("Slot${slotIdx}_L0", leftSlot0Root)
            val left1Map = buildLeftMortises("Slot${slotIdx}_L1", leftSlot1Root)
            val rightMap = HashMap<PortType, Entity>()

            // TABLE Right Male Tenon
            val tableMat = pbrMats.getValue(PortType.TABLE)
            val tableCore = coreGlowMats.getValue(PortType.TABLE)
            val tableRight = Entity().apply {
                setName("Slot${slotIdx}_Right_TABLE")
                enabled = false
                addChild(ModelEntity(tableFlangeMesh, tableMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.004f, 0f, 0f)
                })
                addChild(ModelEntity(tableTenonMesh, tableMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.018f, 0f, 0f)
                })
                addChild(ModelEntity(tableInlayMesh, tableCore).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.018f, 0f, 0.002f)
                })
            }
            rightRoot.addChild(tableRight)
            rightMap[PortType.TABLE] = tableRight

            // IMAGE Right Diamond Tenon
            val imgMat = pbrMats.getValue(PortType.IMAGE)
            val imgCore = coreGlowMats.getValue(PortType.IMAGE)
            val imgRight = Entity().apply {
                setName("Slot${slotIdx}_Right_IMAGE")
                enabled = false
                addChild(ModelEntity(imageDiamondMesh, imgMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(0.015f, 0f, 0f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                    }
                })
                addChild(ModelEntity(imageCoreMesh, imgCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(0.016f, 0f, 0.002f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                    }
                })
            }
            rightRoot.addChild(imgRight)
            rightMap[PortType.IMAGE] = imgRight

            // NUMBER Right Round Dowel Tenon
            val numMat = pbrMats.getValue(PortType.NUMBER)
            val numCore = coreGlowMats.getValue(PortType.NUMBER)
            val numRight = Entity().apply {
                setName("Slot${slotIdx}_Right_NUMBER")
                enabled = false
                addChild(ModelEntity(numberStemMesh, numMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(0.006f, 0f, 0f)
                        eulerAngles = EulerAngles(0f, 0f, 90f)
                    }
                })
                addChild(ModelEntity(numberBallMesh, numMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.020f, 0f, 0.001f)
                })
                addChild(ModelEntity(numberBeltMesh, numCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(0.020f, 0f, 0.006f)
                        eulerAngles = EulerAngles(0f, 15f, 0f)
                    }
                })
            }
            rightRoot.addChild(numRight)
            rightMap[PortType.NUMBER] = numRight

            val leftCrimson = Entity().apply {
                setName("Slot${slotIdx}_CrimsonLeft")
                components.get<TransformComponent>()?.position = Vector3(-0.012f, 0f, 0.014f)
                enabled = false
                addChild(ModelEntity(crimsonRingMesh, crimsonMat))
                addChild(ModelEntity(crimsonCoreMesh, crimsonMat))
            }
            val rightCrimson = Entity().apply {
                setName("Slot${slotIdx}_CrimsonRight")
                components.get<TransformComponent>()?.position = Vector3(0.016f, 0f, 0.014f)
                enabled = false
                addChild(ModelEntity(crimsonRingMesh, crimsonMat))
                addChild(ModelEntity(crimsonCoreMesh, crimsonMat))
            }
            leftSlot0Root.addChild(leftCrimson)
            rightRoot.addChild(rightCrimson)

            slotConnectors[slotIdx] = SlotConnectors(
                leftSlot0Root = leftSlot0Root,
                leftSlot1Root = leftSlot1Root,
                rightRoot = rightRoot,
                leftSlot0ByType = left0Map,
                leftSlot1ByType = left1Map,
                rightByType = rightMap,
                leftCrimsonHalo = leftCrimson,
                rightCrimsonHalo = rightCrimson,
            )
        }

        // ---- Hero-Scale 3D Interlocking Lu Ban Lock (6 Carved Walnut/Cedar/Pearwood Burr Bars + Tenon End-Caps + Contact Shadow) ----
        val burrBarX = MeshResource.createBox(Vector3(0.132f, 0.025f, 0.025f), cornerRadius = 0.003f)
        val burrBarY = MeshResource.createBox(Vector3(0.025f, 0.132f, 0.025f), cornerRadius = 0.003f)
        val burrBarZ = MeshResource.createBox(Vector3(0.025f, 0.025f, 0.132f), cornerRadius = 0.003f)
        val burrInlayX = MeshResource.createBox(Vector3(0.136f, 0.007f, 0.027f), cornerRadius = 0.001f)
        val burrInlayY = MeshResource.createBox(Vector3(0.007f, 0.136f, 0.027f), cornerRadius = 0.001f)
        val burrInlayZ = MeshResource.createBox(Vector3(0.027f, 0.007f, 0.136f), cornerRadius = 0.001f)
        val endCapX = MeshResource.createBox(Vector3(0.009f, 0.020f, 0.020f), cornerRadius = 0.002f)
        val endCapY = MeshResource.createBox(Vector3(0.020f, 0.009f, 0.020f), cornerRadius = 0.002f)
        val endCapZ = MeshResource.createBox(Vector3(0.020f, 0.020f, 0.009f), cornerRadius = 0.002f)
        val lockHeartMesh = MeshResource.createBox(Vector3(0.048f, 0.048f, 0.048f), cornerRadius = 0.007f)
        val shadowOuterMesh = MeshResource.createCylinder(height = 0.003f, radius = 0.21f)
        val shadowInnerMesh = MeshResource.createCylinder(height = 0.004f, radius = 0.13f)

        val rosewoodMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.48f, 0.25f, 0.13f, 1.0f))
            setEmissiveColor(Color4(0.16f, 0.08f, 0.03f, 1.0f))
            setRoughness(0.32f)
            setMetallic(0.16f)
        }
        val cedarMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.66f, 0.43f, 0.24f, 1.0f))
            setEmissiveColor(Color4(0.18f, 0.12f, 0.05f, 1.0f))
            setRoughness(0.30f)
            setMetallic(0.14f)
        }
        val pearwoodMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.33f, 0.21f, 0.30f, 1.0f))
            setEmissiveColor(Color4(0.16f, 0.10f, 0.20f, 1.0f))
            setRoughness(0.28f)
            setMetallic(0.24f)
        }
        val heartMat = UnlitMaterial.create().apply {
            setBaseColor(Color4(0.76f, 0.62f, 1.0f, 1.0f))
        }
        val shadowOuterMat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.02f, 0.025f, 0.035f, 0.38f))
        }
        val shadowInnerMat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.01f, 0.015f, 0.022f, 0.62f))
        }

        val luBanRoot = Entity().apply {
            setName("LuBanLockBlock3D")
            components.set(AccessibilityComponent("鲁班锁", "八卡实时折叠木榫块"))
            enabled = false
        }
        val luBanShadow = Entity().apply {
            setName("LuBanContactShadow")
            enabled = false
            addChild(ModelEntity(shadowOuterMesh, shadowOuterMat))
            addChild(ModelEntity(shadowInnerMesh, shadowInnerMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.001f, 0f)
            })
        }
        val goldCapMat = pbrMats.getValue(PortType.TABLE)
        val cyanCapMat = pbrMats.getValue(PortType.NUMBER)
        val amethystCapMat = pbrMats.getValue(PortType.IMAGE)

        fun buildBurrX(): Entity = Entity().apply {
            addChild(ModelEntity(burrBarX, rosewoodMat))
            addChild(ModelEntity(burrInlayX, coreGlowMats.getValue(PortType.TABLE)))
            addChild(ModelEntity(endCapX, goldCapMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0.068f, 0f, 0f)
            })
            addChild(ModelEntity(endCapX, goldCapMat).apply {
                components.get<TransformComponent>()?.position = Vector3(-0.068f, 0f, 0f)
            })
        }
        fun buildBurrY(): Entity = Entity().apply {
            addChild(ModelEntity(burrBarY, cedarMat))
            addChild(ModelEntity(burrInlayY, coreGlowMats.getValue(PortType.NUMBER)))
            addChild(ModelEntity(endCapY, cyanCapMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.068f, 0f)
            })
            addChild(ModelEntity(endCapY, cyanCapMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, -0.068f, 0f)
            })
        }
        fun buildBurrZ(): Entity = Entity().apply {
            addChild(ModelEntity(burrBarZ, pearwoodMat))
            addChild(ModelEntity(burrInlayZ, coreGlowMats.getValue(PortType.IMAGE)))
            addChild(ModelEntity(endCapZ, amethystCapMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0f, 0.068f)
            })
            addChild(ModelEntity(endCapZ, amethystCapMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0f, -0.068f)
            })
        }

        val xA = buildBurrX()
        val xB = buildBurrX()
        val yA = buildBurrY()
        val yB = buildBurrY()
        val zA = buildBurrZ()
        val zB = buildBurrZ()
        val heart = ModelEntity(lockHeartMesh, heartMat)
        luBanRoot.addChild(xA)
        luBanRoot.addChild(xB)
        luBanRoot.addChild(yA)
        luBanRoot.addChild(yB)
        luBanRoot.addChild(zA)
        luBanRoot.addChild(zB)
        luBanRoot.addChild(heart)
        root.addChild(luBanRoot)
        root.addChild(luBanShadow)
        luBanRig = LuBanBurrRig(luBanRoot, luBanShadow, xA, xB, yA, yB, zA, zB, heart)

        // Release static meshes & PBR materials
        tableFlangeMesh.close()
        tableTenonMesh.close()
        tableInlayMesh.close()
        tableJawMesh.close()
        tableRecessMesh.close()
        imageDiamondMesh.close()
        imageCoreMesh.close()
        imageJawWingMesh.close()
        imagePocketMesh.close()
        numberBallMesh.close()
        numberStemMesh.close()
        numberBeltMesh.close()
        numberSocketRingMesh.close()
        numberSocketWellMesh.close()
        crimsonRingMesh.close()
        crimsonCoreMesh.close()
        burrBarX.close()
        burrBarY.close()
        burrBarZ.close()
        burrInlayX.close()
        burrInlayY.close()
        burrInlayZ.close()
        endCapX.close()
        endCapY.close()
        endCapZ.close()
        lockHeartMesh.close()
        shadowOuterMesh.close()
        shadowInnerMesh.close()
        obsidianRecessMat.close()
        crimsonMat.close()
        rosewoodMat.close()
        cedarMat.close()
        pearwoodMat.close()
        heartMat.close()
        shadowOuterMat.close()
        shadowInnerMat.close()
        pbrMats.values.forEach { it.close() }
        coreGlowMats.values.forEach { it.close() }

        // Runtime-swapped luminous materials for conduits & single directional pulse beads
        activeTypeMaterials.clear()
        for (pt in PortType.entries) {
            activeTypeMaterials[pt] = UnlitMaterial.create().apply {
                setBaseColor(
                    Color4(
                        (pt.r * 1.08f).coerceAtMost(1f),
                        (pt.g * 1.08f).coerceAtMost(1f),
                        (pt.b * 1.08f).coerceAtMost(1f),
                        1.0f,
                    )
                )
            }
        }
        val defaultMat = activeTypeMaterials.getValue(PortType.NUMBER)

        // Pooled 3D Conduit Bars (unit length 1m along X, reused for DAG wires & curved Lu Ban Lock arc)
        val conduitMesh = MeshResource.createBox(Vector3(1.0f, 0.008f, 0.008f), cornerRadius = 0.003f)
        conduitPool = EntityPool("DagConduits", CONDUIT_POOL_CAPACITY, root) { idx ->
            ModelEntity(conduitMesh, defaultMat).apply { setName("DagConduit_$idx") }
        }
        conduitMesh.close()

        // Pooled Luminous Light-Bead Pulses (reused for DAG pulses & curved Lu Ban Lock energy stream)
        val beadMesh = MeshResource.createSphere(0.014f)
        pulseBeadPool = EntityPool("DagPulseBeads", PULSE_BEAD_POOL_CAPACITY, root) { idx ->
            ModelEntity(beadMesh, defaultMat).apply { setName("DagPulseBead_$idx") }
        }
        beadMesh.close()

        return luBanRoot
    }

    /** Updates visible 3D mortise (1 or 2 slots) and tenon geometry for a card slot. */
    fun bindSlotPorts(
        slotIdx: Int,
        inputPorts: List<PortType>,
        outputType: PortType?,
        isStale: Boolean = false,
        panelScale: Float = 1f,
    ) {
        val sc = slotConnectors.getOrNull(slotIdx) ?: return
        val halfW = CARD_WIDTH_M * 0.5f
        val twoIn = inputPorts.size >= 2
        sc.isTwoInput = twoIn

        val in0 = inputPorts.getOrNull(0)
        val in1 = inputPorts.getOrNull(1)

        // Position slot 0 centered for 1-input cards, or upper half for 2-input DAG merge cards
        sc.leftSlot0Root.components.get<TransformComponent>()?.position =
            Vector3(-halfW, if (twoIn) TWO_INPUT_SLOT_OFFSET_Y else 0f, 0.006f)
        sc.leftSlot0Root.enabled = (in0 != null)
        sc.leftSlot1Root.enabled = (in1 != null)

        val portScale = if (twoIn) 0.78f else 1.0f
        val invPanel = if (panelScale > 1.05f) 1f / panelScale else 1f
        val finalLeftScale = portScale * invPanel
        sc.leftSlot0Root.components.get<TransformComponent>()?.scaleVector = Vector3(finalLeftScale, finalLeftScale, 1f)
        sc.leftSlot1Root.components.get<TransformComponent>()?.scaleVector = Vector3(finalLeftScale, finalLeftScale, 1f)
        sc.rightRoot.components.get<TransformComponent>()?.scaleVector = Vector3(invPanel, invPanel, 1f)

        for ((type, entity) in sc.leftSlot0ByType) {
            entity.enabled = (type == in0)
        }
        for ((type, entity) in sc.leftSlot1ByType) {
            entity.enabled = (type == in1)
        }
        for ((type, entity) in sc.rightByType) {
            entity.enabled = (type == outputType)
        }

        sc.isStaleSocket = isStale && in0 != null
        if (!sc.isStaleSocket && sc.mismatchLeftTimer <= 0f) {
            sc.leftCrimsonHalo.enabled = false
        }
    }

    fun triggerMismatchFlash(slotIdx: Int, onRightEdge: Boolean, durationSec: Float = 0.72f) {
        val sc = slotConnectors.getOrNull(slotIdx) ?: return
        if (onRightEdge) {
            sc.mismatchRightTimer = durationSec
            sc.rightCrimsonHalo.enabled = true
        } else {
            sc.mismatchLeftTimer = durationSec
            sc.leftCrimsonHalo.enabled = true
        }
    }

    /** Pulses the palm-sized Lu Ban Lock's inner heart on every live evaluation tick. */
    fun pulseLuBanHeart() {
        lockHeartPulse = 1.0f
    }

    /**
     * Per-frame 3D animation tick (runs inside SpatialTickHub — ZERO allocations, ZERO Compose writes).
     */
    fun tick(
        dt: Float,
        edges: List<GraphEdge>,
        cardIdToSlot: Map<String, Int>,
        hiddenSlotMask: BooleanArray,
        slotScales: FloatArray,
        slotExtraZ: FloatArray,
        slotExtraY: FloatArray,
        rig: PanelRig,
        luBanVisible: Boolean,
        luBanFoldProgress: Float,
        luBanWorldPos: Vector3,
        wallPosterWorldPos: Vector3?,
    ) {
        elapsedTime += dt
        pulsePhase = (pulsePhase + dt * 0.95f) % 1f
        if (lockHeartPulse > 0f) {
            lockHeartPulse = (lockHeartPulse - dt * 2.8f).coerceAtLeast(0f)
        }

        val halfW = CARD_WIDTH_M * 0.5f

        val rightSnappedSlots = BooleanArray(MAX_CARD_SLOTS)
        for (e in edges) {
            val fs = cardIdToSlot[e.fromId]
            if (fs != null && fs in 0 until MAX_CARD_SLOTS && !hiddenSlotMask[fs]) {
                rightSnappedSlots[fs] = true
            }
        }

        // 1. Animate 6mm tenon interlock slide & crimson stale/mismatch glows
        for (i in 0 until MAX_CARD_SLOTS) {
            val sc = slotConnectors[i] ?: continue
            val targetSlide = if (rightSnappedSlots[i]) 0.006f else 0f
            sc.rightInterlockSlide += (targetSlide - sc.rightInterlockSlide) * (dt * 14f).coerceAtMost(1f)
            sc.rightRoot.components.get<TransformComponent>()?.position =
                Vector3(halfW + sc.rightInterlockSlide, 0f, 0.006f)

            if (sc.mismatchLeftTimer > 0f) {
                sc.mismatchLeftTimer -= dt
                if (sc.mismatchLeftTimer <= 0f) {
                    sc.mismatchLeftTimer = 0f
                    sc.leftCrimsonHalo.enabled = sc.isStaleSocket
                } else {
                    val pulse = 0.95f + 0.42f * sin(sc.mismatchLeftTimer * 26f)
                    sc.leftCrimsonHalo.enabled = true
                    sc.leftCrimsonHalo.components.get<TransformComponent>()?.scaleVector =
                        Vector3(pulse, pulse, pulse)
                }
            } else if (sc.isStaleSocket && !hiddenSlotMask[i]) {
                val breathe = 0.85f + 0.34f * sin(elapsedTime * 5.0f + i * 0.7f)
                sc.leftCrimsonHalo.enabled = true
                sc.leftCrimsonHalo.components.get<TransformComponent>()?.scaleVector =
                    Vector3(breathe, breathe, breathe)
            } else {
                sc.leftCrimsonHalo.enabled = false
            }

            if (sc.mismatchRightTimer > 0f) {
                sc.mismatchRightTimer -= dt
                if (sc.mismatchRightTimer <= 0f) {
                    sc.mismatchRightTimer = 0f
                    sc.rightCrimsonHalo.enabled = false
                } else {
                    val pulse = 0.95f + 0.42f * sin(sc.mismatchRightTimer * 26f)
                    sc.rightCrimsonHalo.enabled = true
                    sc.rightCrimsonHalo.components.get<TransformComponent>()?.scaleVector =
                        Vector3(pulse, pulse, pulse)
                }
            }
        }

        // 2. Animate Hero-Scale 2.6x 3D Interlocking Lu Ban Lock + Grounding Contact Shadow
        val lbr = luBanRig
        if (lbr != null) {
            lbr.root.enabled = luBanVisible
            lbr.shadowRoot.enabled = luBanVisible
            if (luBanVisible) {
                val t = luBanFoldProgress.coerceIn(0f, 1f)
                val spread = 0.014f + (1f - t) * 0.034f
                val heroScale = 0.50f + (LUBAN_HERO_SCALE - 0.50f) * t
                lbr.root.components.get<TransformComponent>()?.apply {
                    position = luBanWorldPos
                    eulerAngles = EulerAngles(16f, 28f + elapsedTime * 16f, 8f)
                    scaleVector = Vector3(heroScale, heroScale, heroScale)
                }
                lbr.shadowRoot.components.get<TransformComponent>()?.apply {
                    position = Vector3(luBanWorldPos.x, luBanWorldPos.y - 0.185f * (heroScale / LUBAN_HERO_SCALE), luBanWorldPos.z)
                    val sh = 0.45f + 0.55f * t
                    scaleVector = Vector3(sh, 1f, sh)
                }
                lbr.xPairA.components.get<TransformComponent>()?.position = Vector3(0f, spread, spread)
                lbr.xPairB.components.get<TransformComponent>()?.position = Vector3(0f, -spread, -spread)
                lbr.yPairA.components.get<TransformComponent>()?.position = Vector3(spread, 0f, -spread)
                lbr.yPairB.components.get<TransformComponent>()?.position = Vector3(-spread, 0f, spread)
                lbr.zPairA.components.get<TransformComponent>()?.position = Vector3(-spread, spread, 0f)
                lbr.zPairB.components.get<TransformComponent>()?.position = Vector3(spread, -spread, 0f)
                val hs = 0.90f + 0.38f * lockHeartPulse + 0.08f * sin(elapsedTime * 4f)
                lbr.heartCore.components.get<TransformComponent>()?.scaleVector = Vector3(hs, hs, hs)
            }
        }

        // 3. Position Pooled 3D Conduit Wires & Pulse Beads
        // Reuses pre-allocated conduit/bead pools for EITHER visible DAG wires OR the graceful curved Lu Ban Lock energy arc!
        val cPool = conduitPool ?: return
        val bPool = pulseBeadPool ?: return

        val showCurvedArc = luBanVisible && luBanFoldProgress > 0.65f && wallPosterWorldPos != null

        var visibleEdges = 0
        for (edge in edges) {
            val fs = cardIdToSlot[edge.fromId] ?: continue
            val ts = cardIdToSlot[edge.toId] ?: continue
            if (!hiddenSlotMask[fs] && !hiddenSlotMask[ts]) visibleEdges++
        }
        val desiredConduits = (visibleEdges + if (showCurvedArc) LUBAN_ARC_SEGMENTS else 0)
            .coerceAtMost(CONDUIT_POOL_CAPACITY)
        val desiredBeads = (visibleEdges + if (showCurvedArc) LUBAN_ARC_PULSES else 0)
            .coerceAtMost(PULSE_BEAD_POOL_CAPACITY)

        while (activeConduits.size > desiredConduits) {
            cPool.release(activeConduits.removeAt(activeConduits.lastIndex))
        }
        while (activeConduits.size < desiredConduits) {
            val e = cPool.acquire() ?: break
            activeConduits.add(e)
        }
        while (activePulseBeads.size > desiredBeads) {
            bPool.release(activePulseBeads.removeAt(activePulseBeads.lastIndex))
        }
        while (activePulseBeads.size < desiredBeads) {
            val e = bPool.acquire() ?: break
            activePulseBeads.add(e)
        }

        if (cPool.activeCount != lastWatermarkCount) {
            lastWatermarkCount = cPool.activeCount
            SpatialProbe.emit(
                app = "sunmao",
                event = "POOL_WATERMARK",
                fields = mapOf(
                    "conduitsActive" to cPool.activeCount,
                    "conduitsPeak" to cPool.peakWatermark,
                    "beadsActive" to bPool.activeCount,
                    "beadsPeak" to bPool.peakWatermark,
                    "cap" to cPool.capacity,
                ),
            )
        }

        var conduitCursor = 0
        var beadCursor = 0
        for (edge in edges) {
            if (conduitCursor >= activeConduits.size || beadCursor >= activePulseBeads.size) break
            val fs = cardIdToSlot[edge.fromId] ?: continue
            val ts = cardIdToSlot[edge.toId] ?: continue
            if (hiddenSlotMask[fs] || hiddenSlotMask[ts]) continue

            val fromHandle = rig.get(slotId(fs)) ?: continue
            val toHandle = rig.get(slotId(ts)) ?: continue
            val fromScale = slotScales.getOrElse(fs) { 1f }
            val toScale = slotScales.getOrElse(ts) { 1f }
            val toConnectors = slotConnectors.getOrNull(ts)
            val inputYOffset = when {
                toConnectors?.isTwoInput == true && edge.toInputSlot == 0 -> TWO_INPUT_SLOT_OFFSET_Y * toScale
                toConnectors?.isTwoInput == true && edge.toInputSlot == 1 -> -TWO_INPUT_SLOT_OFFSET_Y * toScale
                else -> 0f
            }

            val fromPose = fromHandle.currentPose
            val toPose = toHandle.currentPose
            val startPt = board.boardToWorld(
                x = fromPose.x + halfW * fromScale + 0.010f,
                y = fromPose.y + slotExtraY.getOrElse(fs) { 0f },
                layer = fromPose.layer,
                extraZ = fromHandle.spring.currentZ + slotExtraZ.getOrElse(fs) { 0f } + 0.010f,
            )
            val endPt = board.boardToWorld(
                x = toPose.x - halfW * toScale - 0.010f,
                y = toPose.y + slotExtraY.getOrElse(ts) { 0f } + inputYOffset,
                layer = toPose.layer,
                extraZ = toHandle.spring.currentZ + slotExtraZ.getOrElse(ts) { 0f } + 0.010f,
            )

            val mat = activeTypeMaterials[edge.portType] ?: activeTypeMaterials.getValue(PortType.NUMBER)
            val conduit = activeConduits[conduitCursor]
            conduit.components.get<ModelComponent>()?.materials?.set(0, mat)
            orientBeam(
                conduit,
                Vector3(startPt.x, startPt.y, startPt.z),
                Vector3(endPt.x, endPt.y, endPt.z),
                thickness = 0.008f,
            )

            val bead = activePulseBeads[beadCursor]
            val t = (pulsePhase + beadCursor * 0.17f) % 1f
            val bx = startPt.x + (endPt.x - startPt.x) * t
            val by = startPt.y + (endPt.y - startPt.y) * t
            val bz = startPt.z + (endPt.z - startPt.z) * t + 0.006f + sin(t * PI).toFloat() * 0.008f
            val bs = 0.72f + 0.45f * sin(t * PI).toFloat()
            bead.components.get<ModelComponent>()?.materials?.set(0, mat)
            bead.components.get<TransformComponent>()?.apply {
                position = Vector3(bx, by, bz)
                scaleVector = Vector3(bs, bs, bs)
            }
            conduitCursor++
            beadCursor++
        }

        // Graceful curved multi-segment 3D arc carrying 4 glowing Amethyst/Gold energy pulses from Lu Ban Lock to Wall Poster
        if (showCurvedArc) {
            val targetWall = requireNotNull(wallPosterWorldPos)
            val arcStart = Vector3(luBanWorldPos.x + 0.12f, luBanWorldPos.y + 0.14f, luBanWorldPos.z + 0.02f)
            val arcEnd = Vector3(targetWall.x - 0.22f, targetWall.y - 0.02f, targetWall.z + 0.02f)
            val arcCtrl = Vector3(
                (arcStart.x + arcEnd.x) * 0.5f - 0.04f,
                maxOf(arcStart.y, arcEnd.y) + 0.24f,
                (arcStart.z + arcEnd.z) * 0.5f + 0.14f,
            )
            val amethystMat = activeTypeMaterials.getValue(PortType.IMAGE)
            val goldMat = activeTypeMaterials.getValue(PortType.TABLE)

            var prev = arcStart
            for (seg in 1..LUBAN_ARC_SEGMENTS) {
                if (conduitCursor >= activeConduits.size) break
                val u = seg.toFloat() / LUBAN_ARC_SEGMENTS.toFloat()
                val next = evalQuadBezier(arcStart, arcCtrl, arcEnd, u)
                val segEntity = activeConduits[conduitCursor++]
                segEntity.components.get<ModelComponent>()?.materials?.set(0, if (seg % 3 == 0) goldMat else amethystMat)
                val taperedThickness = 0.0055f + 0.0035f * sin(u * PI).toFloat()
                orientBeam(segEntity, prev, next, thickness = taperedThickness)
                prev = next
            }

            for (p in 0 until LUBAN_ARC_PULSES) {
                if (beadCursor >= activePulseBeads.size) break
                val u = (pulsePhase * 0.85f + p.toFloat() / LUBAN_ARC_PULSES.toFloat()) % 1f
                val pt = evalQuadBezier(arcStart, arcCtrl, arcEnd, u)
                val bead = activePulseBeads[beadCursor++]
                bead.components.get<ModelComponent>()?.materials?.set(0, if (p % 2 == 0) amethystMat else goldMat)
                val bs = 0.95f + 0.65f * sin(u * PI).toFloat()
                bead.components.get<TransformComponent>()?.apply {
                    position = Vector3(pt.x, pt.y, pt.z + 0.005f)
                    scaleVector = Vector3(bs, bs, bs)
                }
            }
        }
    }

    private fun evalQuadBezier(p0: Vector3, ctrl: Vector3, p1: Vector3, t: Float): Vector3 {
        val inv = 1f - t
        val a = inv * inv
        val b = 2f * inv * t
        val c = t * t
        return Vector3(
            a * p0.x + b * ctrl.x + c * p1.x,
            a * p0.y + b * ctrl.y + c * p1.y,
            a * p0.z + b * ctrl.z + c * p1.z,
        )
    }

    private fun orientBeam(entity: Entity, p0: Vector3, p1: Vector3, thickness: Float) {
        val dx = p1.x - p0.x
        val dy = p1.y - p0.y
        val dz = p1.z - p0.z
        val distXY = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val dist3D = hypot(distXY.toDouble(), dz.toDouble()).toFloat().coerceAtLeast(0.018f)
        val rollDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        val yawDeg = -Math.toDegrees(atan2(dz.toDouble(), distXY.coerceAtLeast(1e-4f).toDouble())).toFloat()
        entity.components.get<TransformComponent>()?.apply {
            position = Vector3((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f, (p0.z + p1.z) * 0.5f)
            eulerAngles = EulerAngles(0f, yawDeg, rollDeg)
            scaleVector = Vector3(dist3D, thickness / 0.008f, thickness / 0.008f)
        }
    }

    fun dispose() {
        activeConduits.clear()
        activePulseBeads.clear()
        conduitPool?.destroyAll()
        conduitPool = null
        pulseBeadPool?.destroyAll()
        pulseBeadPool = null
        luBanRig = null
        rootEntity?.destroy(true)
        rootEntity = null
        for (i in 0 until MAX_CARD_SLOTS) slotConnectors[i] = null
        activeTypeMaterials.values.forEach { it.close() }
        activeTypeMaterials.clear()
    }

    companion object {
        fun slotId(index: Int): String = "card_slot_$index"
    }
}
