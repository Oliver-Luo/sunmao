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
const val CONDUIT_POOL_CAPACITY: Int = 84
const val PULSE_BEAD_POOL_CAPACITY: Int = 24
const val SNAP_SPARK_POOL_CAPACITY: Int = 12
const val TWO_INPUT_SLOT_OFFSET_Y: Float = 0.048f
const val LUBAN_HERO_SCALE: Float = 2.6f
const val PLINTH_TOP_Y: Float = 1.060f
const val LUBAN_HERO_WORLD_Y: Float = 1.265f
const val LUBAN_PLINTH_WORLD_X: Float = -0.74f
const val LUBAN_PLINTH_WORLD_Z: Float = -1.48f
private const val OPEN_WIRE_SEGMENTS: Int = 6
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
        val plinthRoot: Entity,
        val topContactShadow: Entity,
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
    private var snapSparkPool: EntityPool? = null
    private var luBanRig: LuBanBurrRig? = null

    // Shared runtime-swapped luminous materials; closed in dispose()
    private val activeTypeMaterials = HashMap<PortType, UnlitMaterial>()
    private var sparkGoldMat: UnlitMaterial? = null
    private var sparkAmberMat: UnlitMaterial? = null
    private val activeConduits = ArrayList<Entity>(CONDUIT_POOL_CAPACITY)
    private val activePulseBeads = ArrayList<Entity>(PULSE_BEAD_POOL_CAPACITY)

    // Pre-allocated primitive arrays for zero-allocation wood-dust snap spark bursts
    private val sparkEntities = arrayOfNulls<Entity>(SNAP_SPARK_POOL_CAPACITY)
    private val sparkActive = BooleanArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkPosX = FloatArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkPosY = FloatArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkPosZ = FloatArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkVelX = FloatArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkVelY = FloatArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkVelZ = FloatArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkAge = FloatArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkLife = FloatArray(SNAP_SPARK_POOL_CAPACITY)
    private val sparkSpin = FloatArray(SNAP_SPARK_POOL_CAPACITY)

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

        // ---- Hero-Scale 3D Interlocking Lu Ban Lock + Floor-Grounded Carved Walnut Display Plinth ----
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

        // Carved Walnut Display Plinth Meshes (grounded flush at y = 0.000m, rising to PLINTH_TOP_Y = 1.060m)
        val plinthSkirtMesh = MeshResource.createBox(Vector3(0.42f, 0.012f, 0.42f), cornerRadius = 0.003f)
        val plinthBaseTierMesh = MeshResource.createBox(Vector3(0.38f, 0.060f, 0.38f), cornerRadius = 0.005f)
        val plinthBaseBrassMesh = MeshResource.createBox(Vector3(0.348f, 0.014f, 0.348f), cornerRadius = 0.002f)
        val plinthStepMesh = MeshResource.createBox(Vector3(0.32f, 0.046f, 0.32f), cornerRadius = 0.004f)
        val plinthColumnCoreMesh = MeshResource.createBox(Vector3(0.24f, 0.780f, 0.24f), cornerRadius = 0.004f)
        val plinthPilasterMesh = MeshResource.createBox(Vector3(0.036f, 0.782f, 0.036f), cornerRadius = 0.004f)
        val plinthBrassStripMesh = MeshResource.createBox(Vector3(0.011f, 0.720f, 0.011f), cornerRadius = 0.002f)
        val plinthJoineryTieMesh = MeshResource.createBox(Vector3(0.284f, 0.024f, 0.284f), cornerRadius = 0.003f)
        val plinthCapitalMesh = MeshResource.createBox(Vector3(0.36f, 0.110f, 0.36f), cornerRadius = 0.005f)
        val plinthCapitalBrassMesh = MeshResource.createBox(Vector3(0.372f, 0.012f, 0.372f), cornerRadius = 0.002f)
        val plinthTopDeckMesh = MeshResource.createBox(Vector3(0.42f, 0.042f, 0.42f), cornerRadius = 0.006f)
        val plinthBrassRimMesh = MeshResource.createBox(Vector3(0.354f, 0.006f, 0.354f), cornerRadius = 0.002f)
        val plinthInlayPadMesh = MeshResource.createBox(Vector3(0.336f, 0.005f, 0.336f), cornerRadius = 0.003f)
        val plinthDovetailKeyMesh = MeshResource.createBox(Vector3(0.026f, 0.018f, 0.010f), cornerRadius = 0.002f)
        // Subtle tight contact shadow plane resting flush ON the plinth top deck (zero mid-air floating blob)
        val topContactShadowMesh = MeshResource.createCylinder(height = 0.0016f, radius = 0.120f)

        val deepWalnutMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.23f, 0.13f, 0.075f, 1.0f))
            setEmissiveColor(Color4(0.06f, 0.032f, 0.015f, 1.0f))
            setRoughness(0.38f)
            setMetallic(0.10f)
        }
        val brushedBrassMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.84f, 0.65f, 0.28f, 1.0f))
            setEmissiveColor(Color4(0.24f, 0.17f, 0.05f, 1.0f))
            setRoughness(0.24f)
            setMetallic(0.86f)
        }
        val ebonyDeckMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.075f, 0.065f, 0.060f, 1.0f))
            setRoughness(0.62f)
            setMetallic(0.12f)
        }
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
        val topContactShadowMat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.015f, 0.012f, 0.010f, 0.48f))
        }

        val luBanRoot = Entity().apply {
            setName("LuBanLockBlock3D")
            components.set(AccessibilityComponent("鲁班锁", "八卡实时折叠木榫块"))
            enabled = false
        }

        // Pre-allocated Floor-Grounded Carved Walnut Display Plinth (y = 0.000m .. 1.060m)
        val plinthRoot = Entity().apply {
            setName("WalnutDisplayPlinth")
            components.set(AccessibilityComponent("胡桃木展台", "胡桃木束铜落地展台与六柱鲁班锁意象木榫核"))
            enabled = false

            // 1. Floor-flush ebony-walnut foot skirt (y = 0.000..0.012m -> zero floor gap from every angle)
            addChild(ModelEntity(plinthSkirtMesh, ebonyDeckMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.006f, 0f)
            })
            // 2. Wide tiered walnut base (y = 0.012..0.072m)
            addChild(ModelEntity(plinthBaseTierMesh, deepWalnutMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.042f, 0f)
            })
            // 3. Brushed-brass base collar band (y = 0.072..0.086m)
            addChild(ModelEntity(plinthBaseBrassMesh, brushedBrassMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.079f, 0f)
            })
            // 4. Lower stepped rosewood moulding (y = 0.086..0.132m)
            addChild(ModelEntity(plinthStepMesh, rosewoodMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.109f, 0f)
            })
            // 5. Central carved walnut pedestal shaft (y = 0.132..0.912m)
            addChild(ModelEntity(plinthColumnCoreMesh, deepWalnutMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.522f, 0f)
            })
            // 4 corner rosewood pilasters + vertical brass mortise inlay strips
            val cornerOffsets = arrayOf(-0.118f to -0.118f, 0.118f to -0.118f, -0.118f to 0.118f, 0.118f to 0.118f)
            for ((cx, cz) in cornerOffsets) {
                addChild(ModelEntity(plinthPilasterMesh, rosewoodMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(cx, 0.522f, cz)
                })
                addChild(ModelEntity(plinthBrassStripMesh, brushedBrassMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(cx * 1.12f, 0.522f, cz * 1.12f)
                })
            }
            // 2 horizontal dovetail joinery tie-rails along the column
            addChild(ModelEntity(plinthJoineryTieMesh, cedarMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.34f, 0f)
            })
            addChild(ModelEntity(plinthJoineryTieMesh, cedarMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.69f, 0f)
            })
            // 6. Upper capital & nameplate apron (y = 0.910..1.020m) with twin brass trim collars + dovetail keys
            addChild(ModelEntity(plinthCapitalBrassMesh, brushedBrassMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.914f, 0f)
            })
            addChild(ModelEntity(plinthCapitalMesh, rosewoodMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 0.965f, 0f)
            })
            addChild(ModelEntity(plinthCapitalBrassMesh, brushedBrassMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 1.016f, 0f)
            })
            // Dovetail brass corner keys on left/right sides of the capital
            for (sx in floatArrayOf(-0.182f, 0.182f)) {
                addChild(ModelEntity(plinthDovetailKeyMesh, brushedBrassMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(sx, 0.965f, 0.11f)
                        eulerAngles = EulerAngles(0f, 90f, 0f)
                    }
                })
                addChild(ModelEntity(plinthDovetailKeyMesh, brushedBrassMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(sx, 0.965f, -0.11f)
                        eulerAngles = EulerAngles(0f, 90f, 0f)
                    }
                })
            }
            // 7. Beveled walnut top display deck (y = 1.019..1.061m) + brass rim + recessed ebony inlay
            addChild(ModelEntity(plinthTopDeckMesh, deepWalnutMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 1.040f, 0f)
            })
            addChild(ModelEntity(plinthBrassRimMesh, brushedBrassMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 1.061f, 0f)
            })
            addChild(ModelEntity(plinthInlayPadMesh, ebonyDeckMat).apply {
                components.get<TransformComponent>()?.position = Vector3(0f, 1.062f, 0f)
            })
        }

        // Tight subtle contact shadow seated directly on the walnut plinth top deck (y = 1.065m)
        val topContactShadow = ModelEntity(topContactShadowMesh, topContactShadowMat).apply {
            setName("PlinthTopContactShadow")
            components.get<TransformComponent>()?.position = Vector3(0f, PLINTH_TOP_Y + 0.0055f, 0f)
            enabled = false
        }
        plinthRoot.addChild(topContactShadow)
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
        root.addChild(plinthRoot)
        root.addChild(luBanRoot)
        luBanRig = LuBanBurrRig(luBanRoot, plinthRoot, topContactShadow, xA, xB, yA, yB, zA, zB, heart)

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
        plinthSkirtMesh.close()
        plinthBaseTierMesh.close()
        plinthBaseBrassMesh.close()
        plinthStepMesh.close()
        plinthColumnCoreMesh.close()
        plinthPilasterMesh.close()
        plinthBrassStripMesh.close()
        plinthJoineryTieMesh.close()
        plinthCapitalMesh.close()
        plinthCapitalBrassMesh.close()
        plinthTopDeckMesh.close()
        plinthBrassRimMesh.close()
        plinthInlayPadMesh.close()
        plinthDovetailKeyMesh.close()
        topContactShadowMesh.close()
        obsidianRecessMat.close()
        crimsonMat.close()
        deepWalnutMat.close()
        brushedBrassMat.close()
        ebonyDeckMat.close()
        rosewoodMat.close()
        cedarMat.close()
        pearwoodMat.close()
        heartMat.close()
        topContactShadowMat.close()
        pbrMats.values.forEach { it.close() }
        coreGlowMats.values.forEach { it.close() }

        // Runtime-swapped luminous materials for conduits, pulse beads, and wood-dust snap sparks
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
        val goldSpark = UnlitMaterial.create().apply {
            setBaseColor(Color4(1.0f, 0.84f, 0.40f, 1.0f))
        }
        val amberSpark = UnlitMaterial.create().apply {
            setBaseColor(Color4(1.0f, 0.62f, 0.24f, 1.0f))
        }
        sparkGoldMat = goldSpark
        sparkAmberMat = amberSpark
        val defaultMat = activeTypeMaterials.getValue(PortType.NUMBER)

        // Pooled 3D Conduit Segments (unit length 1m along X, reused for Bézier DAG wires & Lu Ban arc)
        val conduitMesh = MeshResource.createBox(Vector3(1.0f, 0.008f, 0.008f), cornerRadius = 0.003f)
        conduitPool = EntityPool("DagConduits", CONDUIT_POOL_CAPACITY, root) { idx ->
            ModelEntity(conduitMesh, defaultMat).apply { setName("DagConduit_$idx") }
        }
        conduitMesh.close()

        // Pooled Luminous Light-Bead Pulses (reused for Bézier DAG pulses & Lu Ban energy stream)
        val beadMesh = MeshResource.createSphere(0.014f)
        pulseBeadPool = EntityPool("DagPulseBeads", PULSE_BEAD_POOL_CAPACITY, root) { idx ->
            ModelEntity(beadMesh, defaultMat).apply { setName("DagPulseBead_$idx") }
        }
        beadMesh.close()

        // Pooled Gold/Amber Wood-Dust Snap Spark Motes (12 rotated diamond chips, ZERO runtime alloc)
        val sparkMesh = MeshResource.createBox(Vector3(0.012f, 0.012f, 0.012f), cornerRadius = 0.002f)
        snapSparkPool = EntityPool("SnapSparkBurst", SNAP_SPARK_POOL_CAPACITY, root) { idx ->
            val mat = if (idx % 2 == 0) goldSpark else amberSpark
            ModelEntity(sparkMesh, mat).apply {
                setName("SnapSpark_$idx")
                components.get<TransformComponent>()?.eulerAngles = EulerAngles(35f, 45f, 45f)
            }
        }
        sparkMesh.close()
        for (i in 0 until SNAP_SPARK_POOL_CAPACITY) {
            sparkEntities[i] = null
            sparkActive[i] = false
        }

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
     * Pops a zero-allocation radial burst of 12 pooled gold/amber wood-dust diamond motes
     * at the mortise seam whenever two cards snap together or the Lu Ban Lock seats/unfolds.
     */
    fun triggerSnapSparkBurst(worldPos: Vector3, portType: PortType = PortType.TABLE) {
        val pool = snapSparkPool ?: return
        val accentMat = activeTypeMaterials[portType]
        val goldMat = sparkGoldMat
        val amberMat = sparkAmberMat

        for (i in 0 until SNAP_SPARK_POOL_CAPACITY) {
            val entity = sparkEntities[i] ?: pool.acquire()?.also { sparkEntities[i] = it } ?: break
            val angle = (i.toFloat() / SNAP_SPARK_POOL_CAPACITY.toFloat()) * (2f * PI.toFloat()) + (i % 3) * 0.14f
            val speed = 0.24f + (i % 4) * 0.075f
            sparkActive[i] = true
            sparkPosX[i] = worldPos.x
            sparkPosY[i] = worldPos.y
            sparkPosZ[i] = worldPos.z + 0.012f
            sparkVelX[i] = kotlin.math.cos(angle.toDouble()).toFloat() * speed
            sparkVelY[i] = kotlin.math.sin(angle.toDouble()).toFloat() * speed + 0.14f
            sparkVelZ[i] = 0.08f + (i % 3) * 0.045f
            sparkAge[i] = 0f
            sparkLife[i] = 0.36f + (i % 3) * 0.08f
            sparkSpin[i] = 280f + (i % 4) * 95f

            val mat = when (i % 3) {
                0 -> goldMat
                1 -> amberMat
                else -> accentMat ?: goldMat
            }
            if (mat != null) {
                entity.components.get<ModelComponent>()?.materials?.set(0, mat)
            }
            entity.enabled = true
            entity.components.get<TransformComponent>()?.apply {
                position = Vector3(sparkPosX[i], sparkPosY[i], sparkPosZ[i])
                scaleVector = Vector3(1.1f, 1.1f, 1.1f)
            }
        }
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
        plinthVisible: Boolean,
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

        // 2. Animate Floor-Grounded Carved Walnut Plinth + Hero 2.6x 3D Lu Ban Lock + Top Contact Shadow
        val lbr = luBanRig
        if (lbr != null) {
            val showPlinth = plinthVisible || luBanVisible
            lbr.plinthRoot.enabled = showPlinth
            lbr.root.enabled = luBanVisible
            lbr.topContactShadow.enabled = luBanVisible
            if (showPlinth) {
                // Grounded strictly at real floor y = 0.000m (zero floor gap from every angle)
                lbr.plinthRoot.components.get<TransformComponent>()?.position =
                    Vector3(luBanWorldPos.x, 0.0f, luBanWorldPos.z)
            }
            if (luBanVisible) {
                val t = luBanFoldProgress.coerceIn(0f, 1f)
                val spread = 0.014f + (1f - t) * 0.034f
                val heroScale = 0.50f + (LUBAN_HERO_SCALE - 0.50f) * t
                val hoverBob = sin(elapsedTime * 2.4f) * 0.005f * t
                lbr.root.components.get<TransformComponent>()?.apply {
                    position = Vector3(luBanWorldPos.x, luBanWorldPos.y + hoverBob, luBanWorldPos.z)
                    eulerAngles = EulerAngles(16f, 28f + elapsedTime * 16f, 8f)
                    scaleVector = Vector3(heroScale, heroScale, heroScale)
                }
                lbr.topContactShadow.components.get<TransformComponent>()?.apply {
                    val sh = 0.55f + 0.45f * t - hoverBob * 4f
                    position = Vector3(0f, PLINTH_TOP_Y + 0.0055f, 0f)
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

        // 2b. Animate Zero-Allocation Pooled Wood-Dust Snap Spark Burst
        val sPool = snapSparkPool
        if (sPool != null) {
            for (i in 0 until SNAP_SPARK_POOL_CAPACITY) {
                if (!sparkActive[i]) continue
                val entity = sparkEntities[i]
                val nextAge = sparkAge[i] + dt
                if (entity == null || nextAge >= sparkLife[i]) {
                    sparkActive[i] = false
                    if (entity != null) {
                        sPool.release(entity)
                        sparkEntities[i] = null
                    }
                    continue
                }
                sparkAge[i] = nextAge
                val norm = nextAge / sparkLife[i]
                sparkVelY[i] -= 0.72f * dt // gentle wood-dust gravity
                sparkPosX[i] += sparkVelX[i] * dt
                sparkPosY[i] += sparkVelY[i] * dt
                sparkPosZ[i] += sparkVelZ[i] * dt
                val drag = (1f - dt * 2.6f).coerceIn(0.6f, 1f)
                sparkVelX[i] *= drag
                sparkVelZ[i] *= drag
                val sc = ((1f - norm) * 1.15f).coerceAtLeast(0.05f)
                val spinAngle = nextAge * sparkSpin[i]
                entity.components.get<TransformComponent>()?.apply {
                    position = Vector3(sparkPosX[i], sparkPosY[i], sparkPosZ[i])
                    eulerAngles = EulerAngles(spinAngle, spinAngle * 0.7f, 45f)
                    scaleVector = Vector3(sc, sc, sc)
                }
            }
        }

        // 3. Position Pooled 3D Bézier Open-DAG Wires & Pulse Beads (zero card-face crossing!)
        val cPool = conduitPool ?: return
        val bPool = pulseBeadPool ?: return

        val showCurvedArc = luBanVisible && luBanFoldProgress > 0.65f && wallPosterWorldPos != null

        var visibleEdges = 0
        for (edge in edges) {
            val fs = cardIdToSlot[edge.fromId] ?: continue
            val ts = cardIdToSlot[edge.toId] ?: continue
            if (!hiddenSlotMask[fs] && !hiddenSlotMask[ts]) visibleEdges++
        }
        val desiredConduits = (visibleEdges * OPEN_WIRE_SEGMENTS + if (showCurvedArc) LUBAN_ARC_SEGMENTS else 0)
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
                    "sparksPeak" to (snapSparkPool?.peakWatermark ?: 0),
                    "cap" to cPool.capacity,
                ),
            )
        }

        var conduitCursor = 0
        var beadCursor = 0
        for (edge in edges) {
            if (conduitCursor + OPEN_WIRE_SEGMENTS > activeConduits.size || beadCursor >= activePulseBeads.size) break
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
                x = fromPose.x + halfW * fromScale + 0.015f,
                y = fromPose.y + slotExtraY.getOrElse(fs) { 0f },
                layer = fromPose.layer,
                extraZ = fromHandle.spring.currentZ + slotExtraZ.getOrElse(fs) { 0f } + 0.012f,
            )
            val endPt = board.boardToWorld(
                x = toPose.x - halfW * toScale - 0.015f,
                y = toPose.y + slotExtraY.getOrElse(ts) { 0f } + inputYOffset,
                layer = toPose.layer,
                extraZ = toHandle.spring.currentZ + slotExtraZ.getOrElse(ts) { 0f } + 0.012f,
            )

            val p0 = Vector3(startPt.x, startPt.y, startPt.z)
            val p1 = Vector3(endPt.x, endPt.y, endPt.z)
            val ctrl = computeClearBezierControl(
                p0 = p0,
                p1 = p1,
                fromSlot = fs,
                toSlot = ts,
                isLowerDualSlot = toConnectors?.isTwoInput == true && edge.toInputSlot == 1,
                hiddenSlotMask = hiddenSlotMask,
                slotScales = slotScales,
                rig = rig,
            )

            val mat = activeTypeMaterials[edge.portType] ?: activeTypeMaterials.getValue(PortType.NUMBER)
            var prev = p0
            for (seg in 1..OPEN_WIRE_SEGMENTS) {
                val u = seg.toFloat() / OPEN_WIRE_SEGMENTS.toFloat()
                val next = evalQuadBezier(p0, ctrl, p1, u)
                val segEntity = activeConduits[conduitCursor++]
                segEntity.components.get<ModelComponent>()?.materials?.set(0, mat)
                val segThick = 0.0062f + 0.0024f * sin(u * PI).toFloat()
                orientBeam(segEntity, prev, next, thickness = segThick)
                prev = next
            }

            val bead = activePulseBeads[beadCursor]
            val t = (pulsePhase + beadCursor * 0.17f) % 1f
            val bp = evalQuadBezier(p0, ctrl, p1, t)
            val bs = 0.72f + 0.48f * sin(t * PI).toFloat()
            bead.components.get<ModelComponent>()?.materials?.set(0, mat)
            bead.components.get<TransformComponent>()?.apply {
                position = Vector3(bp.x, bp.y, bp.z + 0.005f)
                scaleVector = Vector3(bs, bs, bs)
            }
            beadCursor++
        }

        // Graceful curved multi-segment 3D arc carrying 4 glowing Amethyst/Gold energy pulses from Lu Ban Lock to Wall Poster
        if (showCurvedArc) {
            val targetWall = requireNotNull(wallPosterWorldPos)
            val arcStart = Vector3(luBanWorldPos.x + 0.12f, luBanWorldPos.y + 0.14f, luBanWorldPos.z + 0.02f)
            val arcEnd = Vector3(targetWall.x - 0.22f, targetWall.y - 0.02f, targetWall.z + 0.02f)
            val arcCtrl = Vector3(
                (arcStart.x + arcEnd.x) * 0.5f - 0.04f,
                maxOf(arcStart.y, arcEnd.y) + 0.16f,
                (arcStart.z + arcEnd.z) * 0.5f + 0.12f,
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

    /**
     * Computes a graceful 3D quadratic Bézier control point bowing gently in +Z/+Y,
     * automatically lifting cleanly around any intervening card so NO wire ever crosses a card face.
     */
    private fun computeClearBezierControl(
        p0: Vector3,
        p1: Vector3,
        fromSlot: Int,
        toSlot: Int,
        isLowerDualSlot: Boolean,
        hiddenSlotMask: BooleanArray,
        slotScales: FloatArray,
        rig: PanelRig,
    ): Vector3 {
        val midX = (p0.x + p1.x) * 0.5f
        val midY = (p0.y + p1.y) * 0.5f
        val baseZ = maxOf(p0.z, p1.z)
        val dx = p1.x - p0.x
        val dy = p1.y - p0.y
        val spanXY = hypot(dx.toDouble(), dy.toDouble()).toFloat()

        // Natural sculptural arch: lower dual-input bows softly down, others bow softly up & out in +Z
        val defaultYArch = if (isLowerDualSlot) {
            -(0.028f + spanXY * 0.055f).coerceAtMost(0.068f)
        } else {
            (0.026f + spanXY * 0.065f).coerceAtMost(0.082f)
        }
        var ctrlY = midY + defaultYArch
        var ctrlZ = baseZ + (0.032f + spanXY * 0.10f).coerceIn(0.034f, 0.078f)
        var ctrlX = midX

        // Check if wire chord passes near any other visible card's 2D bounding box (zero allocations)
        var blockedTopY = Float.NEGATIVE_INFINITY
        var obstructed = false
        for (k in 0 until MAX_CARD_SLOTS) {
            if (k == fromSlot || k == toSlot || hiddenSlotMask[k]) continue
            val h = rig.get(slotId(k)) ?: continue
            val kPose = h.currentPose
            val kScale = slotScales.getOrElse(k) { 1f }
            val kHalfW = CARD_WIDTH_M * 0.5f * kScale + 0.020f
            val kHalfH = CARD_HEIGHT_M * 0.5f * kScale + 0.020f
            val kWorldX = kPose.x
            val kWorldY = board.centerY + kPose.y

            // Sample 5 interior points along the provisional Bézier arc
            for (step in 1..5) {
                val u = step / 6f
                val inv = 1f - u
                val sx = inv * inv * p0.x + 2f * inv * u * ctrlX + u * u * p1.x
                val sy = inv * inv * p0.y + 2f * inv * u * ctrlY + u * u * p1.y
                if (kotlin.math.abs(sx - kWorldX) < kHalfW && kotlin.math.abs(sy - kWorldY) < kHalfH) {
                    obstructed = true
                    val topEdge = kWorldY + kHalfH
                    if (topEdge > blockedTopY) blockedTopY = topEdge
                    break
                }
            }
        }

        if (obstructed) {
            // Lift curve apex smoothly above obstructing card(s) and bow gently forward in +Z
            val neededY = blockedTopY + 0.095f
            if (neededY > ctrlY) ctrlY = neededY
            ctrlZ = baseZ + 0.082f
        } else if (dx < -0.02f) {
            // Backward-looping or steep vertical edge: bow clearly upward & outward
            ctrlY = maxOf(p0.y, p1.y) + 0.11f
            ctrlZ = baseZ + 0.075f
            ctrlX = midX - 0.025f
        }
        return Vector3(ctrlX, ctrlY, ctrlZ)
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
        for (i in 0 until SNAP_SPARK_POOL_CAPACITY) {
            sparkEntities[i] = null
            sparkActive[i] = false
        }
        conduitPool?.destroyAll()
        conduitPool = null
        pulseBeadPool?.destroyAll()
        pulseBeadPool = null
        snapSparkPool?.destroyAll()
        snapSparkPool = null
        luBanRig = null
        rootEntity?.destroy(true)
        rootEntity = null
        for (i in 0 until MAX_CARD_SLOTS) slotConnectors[i] = null
        activeTypeMaterials.values.forEach { it.close() }
        activeTypeMaterials.clear()
        sparkGoldMat?.close()
        sparkGoldMat = null
        sparkAmberMat?.close()
        sparkAmberMat = null
    }

    companion object {
        fun slotId(index: Int): String = "card_slot_$index"
    }
}
