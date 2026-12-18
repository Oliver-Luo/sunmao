package com.oliverluo.sunmao.scene

import com.oliverluo.spatialkit.BoardSpec
import com.oliverluo.spatialkit.EntityPool
import com.oliverluo.spatialkit.PanelRig
import com.oliverluo.spatialkit.SpatialProbe
import com.oliverluo.sunmao.graph.GraphEdge
import com.oliverluo.sunmao.graph.PortType
import com.pico.spatial.core.ecs.AccessibilityComponent
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshIndexSizeType
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.MeshVertexAttribute
import com.pico.spatial.core.ecs.resource.MeshVertexAttributeType
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PrimitiveType
import com.pico.spatial.core.ecs.resource.RawMesh
import com.pico.spatial.core.ecs.resource.RawMeshDescriptorBuilder
import com.pico.spatial.core.ecs.resource.RawMeshStreamAttribute
import com.pico.spatial.core.ecs.resource.RawMeshStreamLayout
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

const val CARD_WIDTH_M: Float = 0.33f
const val CARD_HEIGHT_M: Float = 0.26f
const val MAX_CARD_SLOTS: Int = 12
const val CONDUIT_POOL_CAPACITY: Int = 84
const val PULSE_BEAD_POOL_CAPACITY: Int = 24
const val SNAP_SPARK_POOL_CAPACITY: Int = 12
const val TWO_INPUT_SLOT_OFFSET_Y: Float = 0.060f
const val LUBAN_HERO_SCALE: Float = 2.6f
const val PLINTH_TOP_Y: Float = 1.060f
const val LUBAN_HERO_WORLD_Y: Float = 1.265f
const val LUBAN_PLINTH_WORLD_X: Float = -0.74f
const val LUBAN_PLINTH_WORLD_Z: Float = -1.48f
const val PLINTH_NAMEPLATE_W: Float = 0.26f
const val PLINTH_NAMEPLATE_H: Float = 0.108f
const val PLINTH_NAMEPLATE_WORLD_X: Float = -0.79f
const val PLINTH_NAMEPLATE_WORLD_Y: Float = 0.965f
const val PLINTH_NAMEPLATE_WORLD_Z: Float = LUBAN_PLINTH_WORLD_Z + 0.206f
const val PLINTH_NAMEPLATE_PITCH_DEG: Float = -12f
internal const val ADJACENT_SEAM_MAX_M: Float = 0.035f
internal const val SHORT_ARC_MAX_M: Float = 0.18f
internal const val SHORT_WIRE_SEGMENTS: Int = 3
internal const val OPEN_WIRE_SEGMENTS: Int = 6
private const val CONDUIT_BASE_THICKNESS_M: Float = 0.005f
private const val LUBAN_ARC_SEGMENTS: Int = 10
private const val LUBAN_ARC_PULSES: Int = 3
private const val OPEN_POSTER_ARC_SEGMENTS: Int = 6
private const val OPEN_POSTER_ARC_PULSES: Int = 2
private const val MAX_EDGE_PULSES: Int = 32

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

    // Shared runtime-swapped luminous & calm-idle materials & batched static meshes; closed in dispose()
    private val activeTypeMaterials = HashMap<PortType, UnlitMaterial>()
    private val idleTypeMaterials = HashMap<PortType, UnlitMaterial>()
    private val ownedStaticMeshes = ArrayList<MeshResource>(4)
    private val ownedStaticMaterials = ArrayList<Material>(12)
    private val ownedStaticTextures = ArrayList<TextureResource>(16)
    private var sparkGoldMat: UnlitMaterial? = null
    private var sparkAmberMat: UnlitMaterial? = null
    private var heroArcConduitMat: UnlitMaterial? = null
    private var heroLeadBeadMat: UnlitMaterial? = null
    private var heroTrailBeadMat: UnlitMaterial? = null
    private val activeConduits = ArrayList<Entity>(CONDUIT_POOL_CAPACITY)
    private val activePulseBeads = ArrayList<Entity>(PULSE_BEAD_POOL_CAPACITY)

    // Pre-allocated zero-allocation frame scratch & real causal edge-pulse arrays
    private val rightSnappedSlots = BooleanArray(MAX_CARD_SLOTS)
    private val slotPulseGlow = FloatArray(MAX_CARD_SLOTS)
    private val edgePulseActive = BooleanArray(MAX_EDGE_PULSES)
    private val edgePulseFromSlot = IntArray(MAX_EDGE_PULSES)
    private val edgePulseToSlot = IntArray(MAX_EDGE_PULSES)
    private val edgePulseInputSlot = IntArray(MAX_EDGE_PULSES)
    private val edgePulseDelay = FloatArray(MAX_EDGE_PULSES)
    private val edgePulseProgress = FloatArray(MAX_EDGE_PULSES)
    private val edgeSegPlan = IntArray(MAX_EDGE_PULSES)
    private val edgeFoldFade = FloatArray(MAX_EDGE_PULSES)
    private val edgeMatchedPulse = IntArray(MAX_EDGE_PULSES)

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
    private var arcPhase: Float = 0f
    private var luBanYawDeg: Float = 28f
    private var luBanSettlePauseSec: Float = 0f
    private var prevLuBanT: Float = 0f
    private var heroArcWaveActive: Boolean = false
    private var heroArcWaveProgress: Float = 0f
    private var lastHeroImageUpdateSec: Float = -10f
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

        // NUMBER: Cyan Round Dowel Tenon + Sculpted Ring Socket (17.5mm crisp dowel ball, no seam blob)
        val numberBallMesh = MeshResource.createSphere(0.0175f)
        val numberStemMesh = MeshResource.createCylinder(0.020f, 0.0085f)
        val numberBeltMesh = MeshResource.createTorus(0.016f, 0.0034f)
        val numberSocketRingMesh = MeshResource.createTorus(0.022f, 0.007f)
        val numberSocketWellMesh = MeshResource.createCylinder(0.014f, 0.016f)

        // Crimson (#FF5A4D) Stale / Repulsion Halo
        val crimsonRingMesh = MeshResource.createTorus(0.028f, 0.0065f)
        val crimsonCoreMesh = MeshResource.createSphere(0.015f)

        // ---- Hardwood + Brushed Metallic PBR Materials (museum-craft oiled wood + restrained metallic gleam) ----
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
                        (pt.r * 0.16f).coerceAtMost(1f),
                        (pt.g * 0.16f).coerceAtMost(1f),
                        (pt.b * 0.16f).coerceAtMost(1f),
                        1.0f,
                    )
                )
                setRoughness(0.31f)
                setMetallic(0.76f)
            }
        }
        val coreGlowMats = PortType.entries.associateWith { pt ->
            UnlitMaterial.create().apply {
                setBaseColor(
                    Color4(
                        (pt.r * 0.92f + 0.08f).coerceAtMost(1f),
                        (pt.g * 0.92f + 0.08f).coerceAtMost(1f),
                        (pt.b * 0.92f + 0.08f).coerceAtMost(1f),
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
        // Batched into multi-submesh RawMesh resources:
        // - WalnutDisplayPlinth: 25 static boxes -> 1 multi-material ModelEntity (-24 entities)
        // - 6 Lu Ban Burr bars: 24 boxes + 6 wrappers -> 6 single multi-material ModelEntities (-24 ECS entities)
        val lockHeartMesh = MeshResource.createBox(Vector3(0.048f, 0.048f, 0.048f), cornerRadius = 0.007f)
        // Subtle tight contact shadow plane resting flush ON the plinth top deck (zero mid-air floating blob)
        val topContactShadowMesh = MeshResource.createCylinder(height = 0.0016f, radius = 0.120f)

        val deepWalnutMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.15f, 0.080f, 0.042f, 1.0f))
            setEmissiveColor(Color4(0.022f, 0.011f, 0.005f, 1.0f))
            setRoughness(0.38f)
            setMetallic(0.04f)
            applyAssetPbrTextures(this, "walnut")
        }
        val brushedBrassMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.88f, 0.68f, 0.26f, 1.0f))
            setEmissiveColor(Color4(0.12f, 0.085f, 0.025f, 1.0f))
            setRoughness(0.24f)
            setMetallic(0.90f)
            applyAssetPbrTextures(this, "brass")
        }
        val ebonyDeckMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.045f, 0.040f, 0.038f, 1.0f))
            setRoughness(0.40f)
            setMetallic(0.08f)
        }
        val rosewoodMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.35f, 0.145f, 0.072f, 1.0f))
            setEmissiveColor(Color4(0.038f, 0.016f, 0.007f, 1.0f))
            setRoughness(0.37f)
            setMetallic(0.04f)
            applyAssetPbrTextures(this, "rosewood")
        }
        val cedarMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.56f, 0.32f, 0.15f, 1.0f))
            setEmissiveColor(Color4(0.048f, 0.027f, 0.011f, 1.0f))
            setRoughness(0.39f)
            setMetallic(0.03f)
            applyAssetPbrTextures(this, "hinoki")
        }
        val pearwoodMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.23f, 0.115f, 0.185f, 1.0f))
            setEmissiveColor(Color4(0.030f, 0.016f, 0.028f, 1.0f))
            setRoughness(0.36f)
            setMetallic(0.04f)
            applyAssetPbrTextures(this, "pearwood")
        }
        val heartMat = UnlitMaterial.create().apply {
            setBaseColor(Color4(0.82f, 0.70f, 1.0f, 1.0f))
        }
        val topContactShadowMat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.015f, 0.012f, 0.010f, 0.33f))
        }

        val luBanRoot = Entity().apply {
            setName("LuBanLockBlock3D")
            components.set(AccessibilityComponent("鲁班锁", "八卡实时折叠木榫块"))
            enabled = false
        }

        // 1. Batched Floor-Grounded Carved Walnut Display Plinth (y = 0.000m .. 1.060m, 1 ModelEntity!)
        val plinthBatchMesh = createBatchedMeshResource(
            batch = StaticBoxBatchBuilder.buildWalnutPlinthBatch(),
            meshName = "WalnutDisplayPlinthBatched",
        )
        val plinthMaterials = arrayOf<Material>(
            deepWalnutMat,
            brushedBrassMat,
            rosewoodMat,
            ebonyDeckMat,
            cedarMat,
        )
        val plinthRoot = Entity().apply {
            setName("WalnutDisplayPlinth")
            components.set(AccessibilityComponent("胡桃木展台", "胡桃木束铜落地展台与六柱鲁班锁意象木榫核"))
            enabled = false
            addChild(ModelEntity(plinthBatchMesh, plinthMaterials).apply {
                setName("WalnutPlinthBody")
            })
        }

        // Tight subtle contact shadow seated directly on the walnut plinth top deck (y = 1.065m)
        val topContactShadow = ModelEntity(topContactShadowMesh, topContactShadowMat).apply {
            setName("PlinthTopContactShadow")
            components.get<TransformComponent>()?.position = Vector3(0f, PLINTH_TOP_Y + 0.0055f, 0f)
            enabled = false
        }
        plinthRoot.addChild(topContactShadow)

        // 2. Batched 6-Bar Interlocking Lu Ban Lock (3 shared static meshes -> 6 single ModelEntities!)
        val burrXMesh = createBatchedMeshResource(StaticBoxBatchBuilder.buildLuBanBurrBarBatch('X'), "LuBanBurrXBatched")
        val burrYMesh = createBatchedMeshResource(StaticBoxBatchBuilder.buildLuBanBurrBarBatch('Y'), "LuBanBurrYBatched")
        val burrZMesh = createBatchedMeshResource(StaticBoxBatchBuilder.buildLuBanBurrBarBatch('Z'), "LuBanBurrZBatched")

        val goldCapMat = pbrMats.getValue(PortType.TABLE)
        val cyanCapMat = pbrMats.getValue(PortType.NUMBER)
        val amethystCapMat = pbrMats.getValue(PortType.IMAGE)

        val burrXMats = arrayOf<Material>(rosewoodMat, coreGlowMats.getValue(PortType.TABLE), goldCapMat)
        val burrYMats = arrayOf<Material>(cedarMat, coreGlowMats.getValue(PortType.NUMBER), cyanCapMat)
        val burrZMats = arrayOf<Material>(pearwoodMat, coreGlowMats.getValue(PortType.IMAGE), amethystCapMat)

        val xA = ModelEntity(burrXMesh, burrXMats).apply { setName("LuBanBurr_XA") }
        val xB = ModelEntity(burrXMesh, burrXMats).apply { setName("LuBanBurr_XB") }
        val yA = ModelEntity(burrYMesh, burrYMats).apply { setName("LuBanBurr_YA") }
        val yB = ModelEntity(burrYMesh, burrYMats).apply { setName("LuBanBurr_YB") }
        val zA = ModelEntity(burrZMesh, burrZMats).apply { setName("LuBanBurr_ZA") }
        val zB = ModelEntity(burrZMesh, burrZMats).apply { setName("LuBanBurr_ZB") }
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

        // Retain batched meshes & their materials until dispose()
        ownedStaticMeshes.add(plinthBatchMesh)
        ownedStaticMeshes.add(burrXMesh)
        ownedStaticMeshes.add(burrYMesh)
        ownedStaticMeshes.add(burrZMesh)
        ownedStaticMaterials.add(deepWalnutMat)
        ownedStaticMaterials.add(brushedBrassMat)
        ownedStaticMaterials.add(ebonyDeckMat)
        ownedStaticMaterials.add(rosewoodMat)
        ownedStaticMaterials.add(cedarMat)
        ownedStaticMaterials.add(pearwoodMat)
        ownedStaticMaterials.addAll(pbrMats.values)
        ownedStaticMaterials.addAll(coreGlowMats.values)

        // Release remaining one-shot primitive meshes & non-batched materials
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
        lockHeartMesh.close()
        topContactShadowMesh.close()
        obsidianRecessMat.close()
        crimsonMat.close()
        heartMat.close()
        topContactShadowMat.close()

        // Runtime-swapped luminous & calm-idle materials for conduits, pulse beads, hero arc, and snap sparks
        // MUST call toGlobal() so PICO Spatial SDK never auto-closes them when ModelComponent.materials[0] swaps!
        activeTypeMaterials.clear()
        idleTypeMaterials.clear()
        for (pt in PortType.entries) {
            activeTypeMaterials[pt] = UnlitMaterial.create().apply {
                setBaseColor(
                    Color4(
                        (pt.r * 1.06f).coerceAtMost(1f),
                        (pt.g * 1.06f).coerceAtMost(1f),
                        (pt.b * 1.06f).coerceAtMost(1f),
                        1.0f,
                    )
                )
                toGlobal()
            }
            idleTypeMaterials[pt] = UnlitMaterial.create().apply {
                setBaseColor(
                    Color4(
                        (pt.r * 0.44f + 0.05f).coerceAtMost(1f),
                        (pt.g * 0.44f + 0.05f).coerceAtMost(1f),
                        (pt.b * 0.44f + 0.05f).coerceAtMost(1f),
                        1.0f,
                    )
                )
                toGlobal()
            }
        }
        heroArcConduitMat = UnlitMaterial.create().apply {
            setBaseColor(Color4(0.46f, 0.30f, 0.78f, 1.0f))
            toGlobal()
        }
        heroLeadBeadMat = UnlitMaterial.create().apply {
            setBaseColor(Color4(0.94f, 0.88f, 1.0f, 1.0f))
            toGlobal()
        }
        heroTrailBeadMat = UnlitMaterial.create().apply {
            setBaseColor(Color4(0.68f, 0.48f, 0.96f, 1.0f))
            toGlobal()
        }
        val goldSpark = UnlitMaterial.create().apply {
            setBaseColor(Color4(1.0f, 0.84f, 0.40f, 1.0f))
            toGlobal()
        }
        val amberSpark = UnlitMaterial.create().apply {
            setBaseColor(Color4(1.0f, 0.62f, 0.24f, 1.0f))
            toGlobal()
        }
        sparkGoldMat = goldSpark
        sparkAmberMat = amberSpark
        val defaultMat = idleTypeMaterials.getValue(PortType.NUMBER)

        // Pooled 3D Conduit Segments (unit length 1m along X, refined 5mm cross-section)
        val conduitMesh = MeshResource.createBox(
            Vector3(1.0f, CONDUIT_BASE_THICKNESS_M, CONDUIT_BASE_THICKNESS_M),
            cornerRadius = 0.002f,
        )
        conduitPool = EntityPool("DagConduits", CONDUIT_POOL_CAPACITY, root) { idx ->
            ModelEntity(conduitMesh, defaultMat).apply { setName("DagConduit_$idx") }
        }
        conduitMesh.close()

        // Pooled Luminous Light-Bead Pulses (refined 8.5mm bead, zero seam blobbing)
        val beadMesh = MeshResource.createSphere(0.0085f)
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
     * Triggers real causal edge-pulse beads strictly along edges belonging to the incrementally
     * evaluated downstream subgraph (zero heap allocation, fixed-size pulse table).
     */
    fun triggerCausalEdgeWave(
        evaluatedOrder: List<String>,
        hopDepths: Map<String, Int>,
        edges: List<GraphEdge>,
        cardIdToSlot: Map<String, Int>,
        hasImageUpdate: Boolean,
    ) {
        if (evaluatedOrder.isEmpty()) return
        val affected = evaluatedOrder.toHashSet()
        for (id in evaluatedOrder) {
            val s = cardIdToSlot[id]
            if (s != null && s in 0 until MAX_CARD_SLOTS) {
                slotPulseGlow[s] = 1.0f
            }
        }
        for (edge in edges) {
            if (edge.fromId !in affected || edge.toId !in affected) continue
            val fs = cardIdToSlot[edge.fromId] ?: continue
            val ts = cardIdToSlot[edge.toId] ?: continue
            val hop = hopDepths[edge.fromId] ?: 0
            val delay = (hop * 0.085f).coerceAtMost(0.45f)

            // Reuse existing pulse entry for this exact edge, else pick first free slot
            var slot = -1
            for (k in 0 until MAX_EDGE_PULSES) {
                if (edgePulseActive[k] &&
                    edgePulseFromSlot[k] == fs &&
                    edgePulseToSlot[k] == ts &&
                    edgePulseInputSlot[k] == edge.toInputSlot
                ) {
                    slot = k
                    break
                }
            }
            if (slot < 0) {
                for (k in 0 until MAX_EDGE_PULSES) {
                    if (!edgePulseActive[k]) {
                        slot = k
                        break
                    }
                }
            }
            if (slot >= 0) {
                edgePulseActive[slot] = true
                edgePulseFromSlot[slot] = fs
                edgePulseToSlot[slot] = ts
                edgePulseInputSlot[slot] = edge.toInputSlot
                edgePulseDelay[slot] = delay
                edgePulseProgress[slot] = 0f
            }
        }
        if (hasImageUpdate) {
            heroArcWaveActive = true
            heroArcWaveProgress = 0f
            lastHeroImageUpdateSec = elapsedTime
        }
    }

    fun clearCausalPulses() {
        edgePulseActive.fill(false)
        slotPulseGlow.fill(0f)
        heroArcWaveActive = false
        heroArcWaveProgress = 0f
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
        slotFoldLocalT: FloatArray,
        slotHasWorldOverride: BooleanArray,
        slotWorldX: FloatArray,
        slotWorldY: FloatArray,
        slotWorldZ: FloatArray,
        rig: PanelRig,
        luBanVisible: Boolean,
        plinthVisible: Boolean,
        luBanFoldProgress: Float,
        luBanWorldPos: Vector3,
        wallPosterWorldPos: Vector3?,
    ) {
        elapsedTime += dt
        // Independent continuous phase for Lu Ban hero arc (zero modulo boundary jump!)
        arcPhase = (arcPhase + dt * 0.80f) % 1f
        if (lockHeartPulse > 0f) {
            lockHeartPulse = (lockHeartPulse - dt * 2.8f).coerceAtLeast(0f)
        }
        if (heroArcWaveActive) {
            heroArcWaveProgress += dt * 1.15f
            if (heroArcWaveProgress >= 1.18f) {
                heroArcWaveActive = false
                heroArcWaveProgress = 0f
            }
        }
        for (k in 0 until MAX_EDGE_PULSES) {
            if (!edgePulseActive[k]) continue
            if (edgePulseDelay[k] > 0f) {
                edgePulseDelay[k] = (edgePulseDelay[k] - dt).coerceAtLeast(0f)
            } else {
                edgePulseProgress[k] += dt * 2.6f // ~0.38s crisp causal traverse per hop
                if (edgePulseProgress[k] >= 1f) {
                    edgePulseActive[k] = false
                    edgePulseProgress[k] = 0f
                }
            }
        }
        for (i in 0 until MAX_CARD_SLOTS) {
            if (slotPulseGlow[i] > 0f) {
                slotPulseGlow[i] = (slotPulseGlow[i] - dt * 3.0f).coerceAtLeast(0f)
            }
        }

        val halfW = CARD_WIDTH_M * 0.5f

        rightSnappedSlots.fill(false)
        for (e in edges) {
            val fs = cardIdToSlot[e.fromId]
            if (fs != null && fs in 0 until MAX_CARD_SLOTS && !hiddenSlotMask[fs]) {
                rightSnappedSlots[fs] = true
            }
        }

        // 1. Animate 6mm tenon interlock slide (plus subtle causal micro-seat) & crimson stale/mismatch glows
        for (i in 0 until MAX_CARD_SLOTS) {
            val sc = slotConnectors[i] ?: continue
            val pulseBoost = if (rightSnappedSlots[i]) slotPulseGlow[i] * 0.0022f else 0f
            val targetSlide = (if (rightSnappedSlots[i]) 0.006f else 0f) + pulseBoost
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

        // 2. Animate Floor-Grounded Carved Walnut Plinth + 3-Stage Sequential X->Z->Y Hero 2.6x Lu Ban Lock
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
                if (prevLuBanT < 0.94f && t >= 0.94f) {
                    lockHeartPulse = 1.0f
                    luBanSettlePauseSec = 0.35f
                }
                prevLuBanT = t

                // 3-stage mechanical seating: X gold frame (0.08..0.52) -> Z amethyst interlock (0.30..0.76) -> Y cyan lock (0.55..0.94)
                val sx = 0.014f + 0.034f * (1f - smoothstep01(t, 0.08f, 0.52f))
                val sz = 0.014f + 0.034f * (1f - smoothstep01(t, 0.30f, 0.76f))
                val sy = 0.014f + 0.034f * (1f - smoothstep01(t, 0.55f, 0.94f))
                val heroScale = 0.50f + (LUBAN_HERO_SCALE - 0.50f) * t
                val hoverBob = sin(elapsedTime * 2.2f) * 0.0045f * t

                val yawRateDegPerSec = when {
                    t < 0.94f -> 6.5f // slow deliberate assembly rotation while axes interlock
                    luBanSettlePauseSec > 0f -> {
                        luBanSettlePauseSec = (luBanSettlePauseSec - dt).coerceAtLeast(0f)
                        0f // crisp 0.35s seated mechanical lock pause
                    }
                    else -> 11.0f // stately museum display rotation
                }
                luBanYawDeg = (luBanYawDeg + yawRateDegPerSec * dt) % 360f

                lbr.root.components.get<TransformComponent>()?.apply {
                    position = Vector3(luBanWorldPos.x, luBanWorldPos.y + hoverBob, luBanWorldPos.z)
                    eulerAngles = EulerAngles(16f, luBanYawDeg, 8f)
                    scaleVector = Vector3(heroScale, heroScale, heroScale)
                }
                lbr.topContactShadow.components.get<TransformComponent>()?.apply {
                    val sh = 0.55f + 0.45f * t - hoverBob * 4f
                    position = Vector3(0f, PLINTH_TOP_Y + 0.0055f, 0f)
                    scaleVector = Vector3(sh, 1f, sh)
                }
                lbr.xPairA.components.get<TransformComponent>()?.position = Vector3(0f, sx, sx)
                lbr.xPairB.components.get<TransformComponent>()?.position = Vector3(0f, -sx, -sx)
                lbr.zPairA.components.get<TransformComponent>()?.position = Vector3(-sz, sz, 0f)
                lbr.zPairB.components.get<TransformComponent>()?.position = Vector3(sz, -sz, 0f)
                lbr.yPairA.components.get<TransformComponent>()?.position = Vector3(sy, 0f, -sy)
                lbr.yPairB.components.get<TransformComponent>()?.position = Vector3(-sy, 0f, sy)

                // Center lock core flashes crisply at 0.94..1.00 lock-in then breathes calmly
                val seatFlash = if (t >= 0.94f) (1f - ((t - 0.94f) / 0.06f).coerceIn(0f, 1f)) * 0.28f else 0f
                val hs = 0.88f + 0.38f * lockHeartPulse + seatFlash + 0.06f * sin(elapsedTime * 3.6f)
                lbr.heartCore.components.get<TransformComponent>()?.scaleVector = Vector3(hs, hs, hs)
            } else {
                prevLuBanT = 0f
                luBanSettlePauseSec = 0f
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

        // 3. Position Pooled 3D Bézier Open-DAG Wires & Causal Pulse Beads
        //    - Adjacent same-row joints (seam <= 35mm): pure physical mortise-tenon seating (0 conduits, 0 blobs!)
        //      plus 1 vivid glowing causal bead gliding cleanly across the tenon seam on real evaluation waves
        //    - Short cross-row jumps (<= 180mm): clean 3-segment arc
        //    - Long / dual-input spans: full 6-segment card-clearing Bézier arc
        //    - Open-workbench Wall Poster feed: clean 6-segment royal-amethyst arc + causal bead into live Poster
        //    - During fold transition: unified live world positions + taper/hide above foldT=0.25..0.65 (zero dangling lines!)
        val cPool = conduitPool ?: return
        val bPool = pulseBeadPool ?: return

        val showCurvedArc = luBanVisible && luBanFoldProgress > 0.65f && wallPosterWorldPos != null
        val heroHasActiveStream = showCurvedArc && (heroArcWaveActive || (elapsedTime - lastHeroImageUpdateSec) < 2.2f)

        val edgeCount = minOf(edges.size, MAX_EDGE_PULSES)
        var plannedConduits = 0
        var plannedBeads = 0
        var openPosterSourceSlot = -1
        var openPosterFoldFade = 0f

        for (idx in 0 until edgeCount) {
            edgeSegPlan[idx] = 0
            edgeFoldFade[idx] = 1f
            edgeMatchedPulse[idx] = -1

            val edge = edges[idx]
            val fs = cardIdToSlot[edge.fromId] ?: continue
            val ts = cardIdToSlot[edge.toId]
            if (ts == null) {
                // Wall-widget-only sink (SINK_POSTER) fed directly by a visible board card while unfolded
                if (!showCurvedArc &&
                    wallPosterWorldPos != null &&
                    openPosterSourceSlot < 0 &&
                    edge.portType == PortType.IMAGE &&
                    !hiddenSlotMask[fs]
                ) {
                    val fT = slotFoldLocalT[fs]
                    if (fT < 0.65f) {
                        val fFade = if (fT > 0.25f) ((1f - (fT - 0.25f) / 0.40f).coerceIn(0f, 1f)) else 1f
                        if (fFade > 0.05f) {
                            openPosterSourceSlot = fs
                            openPosterFoldFade = fFade
                        }
                    }
                }
                continue
            }
            if (hiddenSlotMask[fs] || hiddenSlotMask[ts]) continue

            val maxFoldT = maxOf(slotFoldLocalT[fs], slotFoldLocalT[ts])
            if (maxFoldT >= 0.65f) continue
            val foldFade = if (maxFoldT > 0.25f) {
                (1f - (maxFoldT - 0.25f) / 0.40f).coerceIn(0f, 1f)
            } else {
                1f
            }
            if (foldFade <= 0.05f) continue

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

            val fromCenter = resolveCardWorldCenter(fs, fromHandle, slotExtraY, slotExtraZ, slotHasWorldOverride, slotWorldX, slotWorldY, slotWorldZ)
            val toCenter = resolveCardWorldCenter(ts, toHandle, slotExtraY, slotExtraZ, slotHasWorldOverride, slotWorldX, slotWorldY, slotWorldZ)
            val seamDx = (toCenter.x - halfW * toScale) - (fromCenter.x + halfW * fromScale)
            val seamDy = (toCenter.y + inputYOffset) - fromCenter.y
            val seamDz = toCenter.z - fromCenter.z

            val segCount = classifyWireSegments(seamDx, seamDy, seamDz)
            edgeSegPlan[idx] = segCount
            edgeFoldFade[idx] = foldFade
            plannedConduits += segCount

            // Match an active real-evaluation causal pulse (including adjacent physical mortise-tenon seams!)
            if (maxFoldT <= 0.35f) {
                for (k in 0 until MAX_EDGE_PULSES) {
                    if (edgePulseActive[k] &&
                        edgePulseDelay[k] <= 0f &&
                        edgePulseFromSlot[k] == fs &&
                        edgePulseToSlot[k] == ts &&
                        edgePulseInputSlot[k] == edge.toInputSlot
                    ) {
                        edgeMatchedPulse[idx] = k
                        plannedBeads++
                        break
                    }
                }
            }
        }

        val showOpenPosterArc = openPosterSourceSlot >= 0 && openPosterFoldFade > 0.05f && wallPosterWorldPos != null
        val openPosterHasStream = showOpenPosterArc && (heroArcWaveActive || (elapsedTime - lastHeroImageUpdateSec) < 2.2f)

        val desiredConduits = (
            plannedConduits +
                (if (showCurvedArc) LUBAN_ARC_SEGMENTS else 0) +
                (if (showOpenPosterArc) OPEN_POSTER_ARC_SEGMENTS else 0)
            ).coerceAtMost(CONDUIT_POOL_CAPACITY)
        val desiredBeads = (
            plannedBeads +
                (if (heroHasActiveStream) LUBAN_ARC_PULSES else 0) +
                (if (openPosterHasStream) OPEN_POSTER_ARC_PULSES else 0)
            ).coerceAtMost(PULSE_BEAD_POOL_CAPACITY)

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
        for (idx in 0 until edgeCount) {
            val segCount = edgeSegPlan[idx]
            val pulseSlot = edgeMatchedPulse[idx]
            val hasPulse = pulseSlot >= 0
            if (segCount <= 0 && !hasPulse) continue
            if (segCount > 0 && conduitCursor + segCount > activeConduits.size) continue

            val edge = edges[idx]
            val fs = cardIdToSlot[edge.fromId] ?: continue
            val ts = cardIdToSlot[edge.toId] ?: continue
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

            val fromCenter = resolveCardWorldCenter(fs, fromHandle, slotExtraY, slotExtraZ, slotHasWorldOverride, slotWorldX, slotWorldY, slotWorldZ)
            val toCenter = resolveCardWorldCenter(ts, toHandle, slotExtraY, slotExtraZ, slotHasWorldOverride, slotWorldX, slotWorldY, slotWorldZ)
            val fade = edgeFoldFade[idx]

            if (segCount <= 0) {
                // Physical adjacent mortise-tenon seam (0 conduits): glide 1 vivid glowing causal bead across the tenon!
                if (hasPulse && beadCursor < activePulseBeads.size) {
                    val bead = activePulseBeads[beadCursor++]
                    val t = edgePulseProgress[pulseSlot].coerceIn(0f, 1f)
                    val startX = fromCenter.x + halfW * fromScale - 0.022f * fromScale
                    val endX = toCenter.x - halfW * toScale + 0.022f * toScale
                    val bx = startX + (endX - startX) * t
                    val by = fromCenter.y + (toCenter.y + inputYOffset - fromCenter.y) * t
                    val bz = maxOf(fromCenter.z, toCenter.z) + 0.024f + 0.010f * sin(t * PI).toFloat()
                    val bs = (0.86f + 0.42f * sin(t * PI).toFloat()) * fade
                    val brightMat = activeTypeMaterials[edge.portType] ?: activeTypeMaterials.getValue(PortType.NUMBER)
                    bead.enabled = true
                    bead.components.get<ModelComponent>()?.materials?.set(0, brightMat)
                    bead.components.get<TransformComponent>()?.apply {
                        position = Vector3(bx, by, bz)
                        scaleVector = Vector3(bs, bs, bs)
                    }
                }
                continue
            }

            val portOffset = 0.012f * minOf(fromScale, toScale)
            val p0 = Vector3(
                fromCenter.x + halfW * fromScale + portOffset,
                fromCenter.y,
                fromCenter.z + 0.012f,
            )
            val p1 = Vector3(
                toCenter.x - halfW * toScale - portOffset,
                toCenter.y + inputYOffset,
                toCenter.z + 0.012f,
            )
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

            val conduitMat = if (hasPulse) {
                activeTypeMaterials[edge.portType] ?: activeTypeMaterials.getValue(PortType.NUMBER)
            } else {
                idleTypeMaterials[edge.portType] ?: idleTypeMaterials.getValue(PortType.NUMBER)
            }

            var prev = p0
            for (seg in 1..segCount) {
                val u = seg.toFloat() / segCount.toFloat()
                val next = evalQuadBezier(p0, ctrl, p1, u)
                val segEntity = activeConduits[conduitCursor++]
                segEntity.components.get<ModelComponent>()?.materials?.set(0, conduitMat)
                val baseThick = if (hasPulse) 0.0044f + 0.0009f * sin(u * PI).toFloat() else 0.0038f + 0.0007f * sin(u * PI).toFloat()
                orientBeam(segEntity, prev, next, thickness = baseThick * fade)
                prev = next
            }

            if (hasPulse && beadCursor < activePulseBeads.size) {
                val bead = activePulseBeads[beadCursor++]
                val t = edgePulseProgress[pulseSlot].coerceIn(0f, 1f)
                val bp = evalQuadBezier(p0, ctrl, p1, t)
                val bs = (0.76f + 0.36f * sin(t * PI).toFloat()) * fade
                val brightMat = activeTypeMaterials[edge.portType] ?: activeTypeMaterials.getValue(PortType.NUMBER)
                bead.enabled = true
                bead.components.get<ModelComponent>()?.materials?.set(0, brightMat)
                bead.components.get<TransformComponent>()?.apply {
                    position = Vector3(bp.x, bp.y, bp.z + 0.004f)
                    scaleVector = Vector3(bs, bs, bs)
                }
            }
        }

        // Open-workbench royal-amethyst causal arc from the feeding IMAGE card directly into the floating Wall Poster
        if (showOpenPosterArc) {
            val fromHandle = rig.get(slotId(openPosterSourceSlot))
            val targetWall = requireNotNull(wallPosterWorldPos)
            if (fromHandle != null) {
                val fromScale = slotScales.getOrElse(openPosterSourceSlot) { 1f }
                val fromCenter = resolveCardWorldCenter(
                    openPosterSourceSlot,
                    fromHandle,
                    slotExtraY,
                    slotExtraZ,
                    slotHasWorldOverride,
                    slotWorldX,
                    slotWorldY,
                    slotWorldZ,
                )
                val arcStart = Vector3(
                    fromCenter.x + halfW * fromScale + 0.018f * fromScale,
                    fromCenter.y,
                    fromCenter.z + 0.012f,
                )
                val enterFromBottom = arcStart.x >= targetWall.x - 0.18f
                val arcEnd = Vector3(
                    if (enterFromBottom) targetWall.x - 0.10f else targetWall.x - 0.22f,
                    if (enterFromBottom) targetWall.y - 0.19f else targetWall.y - 0.06f,
                    targetWall.z + 0.02f,
                )
                val arcCtrl = Vector3(
                    (arcStart.x + arcEnd.x) * 0.5f + 0.05f,
                    (arcStart.y + arcEnd.y) * 0.5f + 0.05f,
                    (arcStart.z + arcEnd.z) * 0.5f + 0.06f,
                )
                val arcMat = heroArcConduitMat ?: idleTypeMaterials.getValue(PortType.IMAGE)
                val leadMat = heroLeadBeadMat ?: activeTypeMaterials.getValue(PortType.IMAGE)
                val trailMat = heroTrailBeadMat ?: activeTypeMaterials.getValue(PortType.IMAGE)

                var prev = arcStart
                for (seg in 1..OPEN_POSTER_ARC_SEGMENTS) {
                    if (conduitCursor >= activeConduits.size) break
                    val u = seg.toFloat() / OPEN_POSTER_ARC_SEGMENTS.toFloat()
                    val next = evalQuadBezier(arcStart, arcCtrl, arcEnd, u)
                    val segEntity = activeConduits[conduitCursor++]
                    segEntity.components.get<ModelComponent>()?.materials?.set(0, arcMat)
                    val thick = (0.0038f + 0.0012f * sin(u * PI).toFloat()) * openPosterFoldFade
                    orientBeam(segEntity, prev, next, thickness = thick)
                    prev = next
                }

                if (openPosterHasStream) {
                    val leadU = if (heroArcWaveActive) heroArcWaveProgress else arcPhase
                    for (p in 0 until OPEN_POSTER_ARC_PULSES) {
                        if (beadCursor >= activePulseBeads.size) break
                        val bead = activePulseBeads[beadCursor++]
                        val rawU = leadU - p * 0.085f
                        if (heroArcWaveActive && (rawU < 0f || rawU > 1f)) {
                            bead.enabled = false
                            continue
                        }
                        val u = ((rawU % 1f) + 1f) % 1f
                        val pt = evalQuadBezier(arcStart, arcCtrl, arcEnd, u)
                        val envelope = 0.78f + 0.44f * sin(u * PI).toFloat()
                        val bs = envelope * (if (p == 0) 1.08f else 0.72f) * openPosterFoldFade
                        bead.enabled = true
                        bead.components.get<ModelComponent>()?.materials?.set(0, if (p == 0) leadMat else trailMat)
                        bead.components.get<TransformComponent>()?.apply {
                            position = Vector3(pt.x, pt.y, pt.z + 0.004f)
                            scaleVector = Vector3(bs, bs, bs)
                        }
                    }
                }
            }
        }

        // Graceful uniform royal-amethyst 3D IMAGE arc from Lu Ban Lock to Wall Poster
        // with 1 luminous amethyst-white lead bead + 2 decaying trail beads (zero gold alternation, zero modulo jump)
        if (showCurvedArc) {
            val targetWall = requireNotNull(wallPosterWorldPos)
            val arcStart = Vector3(luBanWorldPos.x + 0.12f, luBanWorldPos.y + 0.14f, luBanWorldPos.z + 0.02f)
            val arcEnd = Vector3(targetWall.x - 0.22f, targetWall.y - 0.02f, targetWall.z + 0.02f)
            val arcCtrl = Vector3(
                (arcStart.x + arcEnd.x) * 0.5f - 0.04f,
                maxOf(arcStart.y, arcEnd.y) + 0.16f,
                (arcStart.z + arcEnd.z) * 0.5f + 0.12f,
            )
            val arcMat = heroArcConduitMat ?: idleTypeMaterials.getValue(PortType.IMAGE)
            val leadMat = heroLeadBeadMat ?: activeTypeMaterials.getValue(PortType.IMAGE)
            val trailMat = heroTrailBeadMat ?: activeTypeMaterials.getValue(PortType.IMAGE)

            var prev = arcStart
            for (seg in 1..LUBAN_ARC_SEGMENTS) {
                if (conduitCursor >= activeConduits.size) break
                val u = seg.toFloat() / LUBAN_ARC_SEGMENTS.toFloat()
                val next = evalQuadBezier(arcStart, arcCtrl, arcEnd, u)
                val segEntity = activeConduits[conduitCursor++]
                segEntity.components.get<ModelComponent>()?.materials?.set(0, arcMat)
                val taperedThickness = 0.0042f + 0.0014f * sin(u * PI).toFloat()
                orientBeam(segEntity, prev, next, thickness = taperedThickness)
                prev = next
            }

            if (heroHasActiveStream) {
                val leadU = if (heroArcWaveActive) heroArcWaveProgress else arcPhase
                for (p in 0 until LUBAN_ARC_PULSES) {
                    if (beadCursor >= activePulseBeads.size) break
                    val bead = activePulseBeads[beadCursor++]
                    val rawU = leadU - p * 0.075f
                    if (heroArcWaveActive && (rawU < 0f || rawU > 1f)) {
                        bead.enabled = false
                        continue
                    }
                    val u = ((rawU % 1f) + 1f) % 1f
                    val pt = evalQuadBezier(arcStart, arcCtrl, arcEnd, u)
                    val envelope = 0.72f + 0.48f * sin(u * PI).toFloat()
                    val roleScale = when (p) {
                        0 -> 1.12f // crisp amethyst-white lead pulse
                        1 -> 0.78f // first decaying trail bead
                        else -> 0.56f // second decaying trail bead
                    }
                    val bs = envelope * roleScale
                    bead.enabled = true
                    bead.components.get<ModelComponent>()?.materials?.set(0, if (p == 0) leadMat else trailMat)
                    bead.components.get<TransformComponent>()?.apply {
                        position = Vector3(pt.x, pt.y, pt.z + 0.004f)
                        scaleVector = Vector3(bs, bs, bs)
                    }
                }
            }
        }
    }

    private fun resolveCardWorldCenter(
        slotIdx: Int,
        handle: PanelRig.PanelHandle,
        slotExtraY: FloatArray,
        slotExtraZ: FloatArray,
        slotHasWorldOverride: BooleanArray,
        slotWorldX: FloatArray,
        slotWorldY: FloatArray,
        slotWorldZ: FloatArray,
    ): Vector3 {
        if (slotHasWorldOverride[slotIdx]) {
            return Vector3(slotWorldX[slotIdx], slotWorldY[slotIdx], slotWorldZ[slotIdx])
        }
        val pose = handle.currentPose
        val w = board.boardToWorld(
            x = pose.x,
            y = pose.y + slotExtraY.getOrElse(slotIdx) { 0f },
            layer = pose.layer,
            extraZ = handle.spring.currentZ + slotExtraZ.getOrElse(slotIdx) { 0f },
        )
        return Vector3(w.x, w.y, w.z)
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

        // Adjacent-column cross-row hop (e.g. col 1 row 0 -> col 2 row 1): runs cleanly through the vertical corridor
        // between columns with a gentle forward +Z bow — NEVER launches upward spikes into the ceiling!
        if (kotlin.math.abs(dx) <= 0.11f && kotlin.math.abs(dy) >= 0.08f) {
            return Vector3(midX, midY, baseZ + 0.030f)
        }

        // Natural sculptural arch: lower dual-input bows softly down, others bow softly up & out in +Z
        val defaultYArch = if (isLowerDualSlot) {
            -(0.024f + spanXY * 0.045f).coerceAtMost(0.055f)
        } else {
            (0.022f + spanXY * 0.050f).coerceAtMost(0.068f)
        }
        var ctrlY = midY + defaultYArch
        var ctrlZ = baseZ + (0.028f + spanXY * 0.08f).coerceIn(0.030f, 0.072f)
        var ctrlX = midX

        // Iterative clearance pass (strictly against interior card faces, never gap corridors, bounded arch ceiling!)
        var everObstructed = false
        val maxCtrlY = maxOf(p0.y, p1.y) + 0.15f
        for (pass in 0 until 2) {
            var obstructed = false
            for (k in 0 until MAX_CARD_SLOTS) {
                if (k == fromSlot || k == toSlot || hiddenSlotMask[k]) continue
                val h = rig.get(slotId(k)) ?: continue
                val kPose = h.currentPose
                val kScale = slotScales.getOrElse(k) { 1f }
                val kHalfW = (CARD_WIDTH_M * 0.5f * kScale - 0.014f).coerceAtLeast(0.04f)
                val kHalfH = (CARD_HEIGHT_M * 0.5f * kScale - 0.014f).coerceAtLeast(0.04f)
                val kWorldX = kPose.x
                val kWorldY = board.centerY + kPose.y

                for (step in 2..6) {
                    val u = step / 8f
                    val inv = 1f - u
                    val sx = inv * inv * p0.x + 2f * inv * u * ctrlX + u * u * p1.x
                    val sy = inv * inv * p0.y + 2f * inv * u * ctrlY + u * u * p1.y
                    if (kotlin.math.abs(sx - kWorldX) < kHalfW && kotlin.math.abs(sy - kWorldY) < kHalfH) {
                        obstructed = true
                        everObstructed = true
                        break
                    }
                }
            }
            if (!obstructed) break
            // Gently lift in +Z (in front of card glass) and a restrained bounded arch in Y
            ctrlY = (ctrlY + 0.055f).coerceAtMost(maxCtrlY)
            ctrlZ = (ctrlZ + 0.028f).coerceAtMost(baseZ + 0.085f)
        }
        if (!everObstructed && dx < -0.04f) {
            // Backward-looping edge: graceful bounded upper bow
            ctrlY = (maxOf(p0.y, p1.y) + 0.09f).coerceAtMost(maxCtrlY)
            ctrlZ = baseZ + 0.068f
            ctrlX = midX - 0.020f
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
        val dist3D = hypot(distXY.toDouble(), dz.toDouble()).toFloat()
        if (dist3D < 0.002f || thickness < 0.0005f) {
            entity.enabled = false
            return
        }
        entity.enabled = true
        val rollDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        val yawDeg = -Math.toDegrees(atan2(dz.toDouble(), distXY.coerceAtLeast(1e-4f).toDouble())).toFloat()
        val radialScale = thickness / CONDUIT_BASE_THICKNESS_M
        entity.components.get<TransformComponent>()?.apply {
            position = Vector3((p0.x + p1.x) * 0.5f, (p0.y + p1.y) * 0.5f, (p0.z + p1.z) * 0.5f)
            eulerAngles = EulerAngles(0f, yawDeg, rollDeg)
            scaleVector = Vector3(dist3D, radialScale, radialScale)
        }
    }

    private fun applyAssetPbrTextures(mat: PhysicallyBasedMaterial, prefix: String) {
        val loadedBase = runCatching {
            TextureResource.load("pbr/${prefix}_base.png", LoadType.FROM_ASSETS)
        }.getOrNull()
        val loadedNormal = runCatching {
            TextureResource.load("pbr/${prefix}_normal.png", LoadType.FROM_ASSETS)
        }.getOrNull()
        val loadedRoughness = runCatching {
            TextureResource.load("pbr/${prefix}_roughness.png", LoadType.FROM_ASSETS)
        }.getOrNull()

        if (loadedBase != null) {
            ownedStaticTextures.add(loadedBase)
            mat.setBaseColor(Color4(1.0f, 1.0f, 1.0f, 1.0f))
            mat.setBaseColorTexture(loadedBase)
        }
        if (loadedNormal != null) {
            ownedStaticTextures.add(loadedNormal)
            mat.setNormalTexture(loadedNormal)
        }
        if (loadedRoughness != null) {
            ownedStaticTextures.add(loadedRoughness)
            mat.setRoughness(1.0f)
            mat.setRoughnessTexture(loadedRoughness)
        }
    }

    private fun createBatchedMeshResource(batch: BatchedStaticBoxMesh, meshName: String): MeshResource {
        val descriptor = RawMeshDescriptorBuilder().use { builder ->
            builder
                .streamLayout(
                    RawMeshStreamLayout(
                        bufferSlot = 0,
                        baseOffset = 0,
                        stride = StaticBoxBatchBuilder.VERTEX_STRIDE_BYTES,
                    )
                )
                .streamAttribute(
                    RawMeshStreamAttribute(
                        attribute = MeshVertexAttribute.POSITION,
                        valueType = MeshVertexAttributeType.FLOAT3,
                        isNormalized = false,
                        recordByteOffset = StaticBoxBatchBuilder.OFF_POS,
                        streamLayoutIndex = 0,
                    )
                )
                .streamAttribute(
                    RawMeshStreamAttribute(
                        attribute = MeshVertexAttribute.NORMAL,
                        valueType = MeshVertexAttributeType.FLOAT3,
                        isNormalized = false,
                        recordByteOffset = StaticBoxBatchBuilder.OFF_NRM,
                        streamLayoutIndex = 0,
                    )
                )
                .streamAttribute(
                    RawMeshStreamAttribute(
                        attribute = MeshVertexAttribute.UV0,
                        valueType = MeshVertexAttributeType.FLOAT2,
                        isNormalized = false,
                        recordByteOffset = StaticBoxBatchBuilder.OFF_UV0,
                        streamLayoutIndex = 0,
                    )
                )
                .streamAttribute(
                    RawMeshStreamAttribute(
                        attribute = MeshVertexAttribute.COLOR,
                        valueType = MeshVertexAttributeType.FLOAT4,
                        isNormalized = false,
                        recordByteOffset = StaticBoxBatchBuilder.OFF_COL,
                        streamLayoutIndex = 0,
                    )
                )
                .vertexCount(batch.vertexCount)
                .indexCount(batch.indexCount)
                .indexType(MeshIndexSizeType.UNSIGNED_SHORT)
                .isDynamic(false)
                .boundingBox(
                    BoundingBox(
                        center = Vector3(batch.boundsCenterX, batch.boundsCenterY, batch.boundsCenterZ),
                        halfExtent = Vector3(batch.boundsHalfX, batch.boundsHalfY, batch.boundsHalfZ),
                    )
                )
            for (sub in batch.subMeshes) {
                builder.addSubMesh(sub.indexOffset, sub.indexCount, sub.materialIndex, sub.name, PrimitiveType.TRIANGLES)
            }
            builder.build()
        }
        return descriptor.use { desc ->
            RawMesh.create(desc).use { raw ->
                raw.populateVertexBuffer(0) { buf ->
                    batch.writeVerticesTo(buf)
                    true
                }
                raw.populateIndicesBuffer { buf ->
                    batch.writeIndicesTo(buf)
                    true
                }
                MeshResource.createWithRawMesh(raw, meshName)
            }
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
        ownedStaticMeshes.forEach { runCatching { it.close() } }
        ownedStaticMeshes.clear()
        ownedStaticMaterials.forEach { runCatching { it.close() } }
        ownedStaticMaterials.clear()
        ownedStaticTextures.forEach { runCatching { it.close() } }
        ownedStaticTextures.clear()
        activeTypeMaterials.values.forEach { it.close() }
        activeTypeMaterials.clear()
        idleTypeMaterials.values.forEach { it.close() }
        idleTypeMaterials.clear()
        heroArcConduitMat?.close()
        heroArcConduitMat = null
        heroLeadBeadMat?.close()
        heroLeadBeadMat = null
        heroTrailBeadMat?.close()
        heroTrailBeadMat = null
        sparkGoldMat?.close()
        sparkGoldMat = null
        sparkAmberMat?.close()
        sparkAmberMat = null
    }

    companion object {
        fun slotId(index: Int): String = "card_slot_$index"

        internal fun smoothstep01(t: Float, start: Float, end: Float): Float {
            val u = ((t - start) / (end - start)).coerceIn(0f, 1f)
            return u * u * (3f - 2f * u)
        }

        /** Pure-Kotlin 3-stage sequential X -> Z -> Y Luban Lock axis spread curves (unit-testable). */
        internal fun computeLuBanAxisSpreads(t: Float): FloatArray {
            val clamped = t.coerceIn(0f, 1f)
            val sx = 0.014f + 0.034f * (1f - smoothstep01(clamped, 0.08f, 0.52f))
            val sy = 0.014f + 0.034f * (1f - smoothstep01(clamped, 0.55f, 0.94f))
            val sz = 0.014f + 0.034f * (1f - smoothstep01(clamped, 0.30f, 0.76f))
            return floatArrayOf(sx, sy, sz)
        }

        /**
         * Classifies wire geometry by real mortise-tenon seam distance:
         * - 0 segments for same-row adjacent seams <= 35mm (pure physical joinery, zero blobbing)
         * - 3 segments for short cross-row hops <= 180mm
         * - 6 segments for long / multi-column / dual-input spans
         */
        internal fun classifyWireSegments(seamDx: Float, seamDy: Float, seamDz: Float = 0f): Int {
            val seamDistXY = hypot(seamDx.toDouble(), seamDy.toDouble()).toFloat()
            val seamDist3D = hypot(seamDistXY.toDouble(), seamDz.toDouble()).toFloat()
            if (seamDx >= -0.025f &&
                seamDx <= ADJACENT_SEAM_MAX_M &&
                kotlin.math.abs(seamDy) <= ADJACENT_SEAM_MAX_M &&
                seamDist3D <= ADJACENT_SEAM_MAX_M
            ) {
                return 0
            }
            if (seamDist3D <= SHORT_ARC_MAX_M && seamDx >= -0.01f) {
                return SHORT_WIRE_SEGMENTS
            }
            return OPEN_WIRE_SEGMENTS
        }
    }
}
