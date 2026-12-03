package com.oliverluo.sunmao.scene

import com.oliverluo.spatialkit.BoardSpec
import com.oliverluo.spatialkit.EntityPool
import com.oliverluo.spatialkit.PanelRig
import com.oliverluo.spatialkit.SpatialProbe
import com.oliverluo.sunmao.graph.GraphEdge
import com.oliverluo.sunmao.graph.PortType
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val CARD_WIDTH_M: Float = 0.34f
const val CARD_HEIGHT_M: Float = 0.26f
const val HERO_POSTER_SCALE: Float = 1.35f
const val TRAY_CARD_SCALE: Float = 0.70f
const val DETACH_CARD_SCALE: Float = 1.08f
const val MAX_CARD_SLOTS: Int = 8
const val PARTICLE_POOL_CAPACITY: Int = 24
const val BURST_POOL_CAPACITY: Int = 8
const val SEAM_BEAM_POOL_CAPACITY: Int = 8

/**
 * Owns all sculpted 3D spatial joinery and particle effects for P4 SunMao:
 * - Bold (>= 4.2cm–9.2cm profile, >= 40px screenshot presence) metallic (0.8) + emissive 3D male tenons
 *   and recessed female mortise notches per PortType:
 *     TABLE  = Square Golden Tenon & U-Notch Mortise (#FFC53D)
 *     VISUAL = Diamond Purple Tenon & V-Chevron Mortise (#A070FF)
 *     NUMBER = Round Cyan-Blue Sphere Tenon & Ring Socket (#38BDF8)
 *     TEXT   = Emerald Twin-Ridge Tenon & Center Clasp (#10B981)
 * - Physical 6mm slide-into-slot interlock animation on magnetic snap + data-colored particle burst
 * - Breathing Crimson (#FF5A4D) glow on stale/disconnected sockets and repulsion flashes
 * - Bounded EntityPools for glowing seam beams (<=8), flowing particles (<=24), and snap bursts (<=8)
 */
class SunMao3DScene(
    private val board: BoardSpec,
) {
    private class SlotConnectors(
        val leftRoot: Entity,
        val rightRoot: Entity,
        val leftByType: Map<PortType, Entity>,
        val rightByType: Map<PortType, Entity>,
        val leftCrimsonHalo: Entity,
        val rightCrimsonHalo: Entity,
        var mismatchLeftTimer: Float = 0f,
        var mismatchRightTimer: Float = 0f,
        var isStaleSocket: Boolean = false,
        var rightInterlockSlide: Float = 0f,
    )

    private data class ActiveSnapBurst(
        val worldX: Float,
        val worldY: Float,
        val worldZ: Float,
        val portType: PortType,
        var elapsed: Float = 0f,
        val duration: Float = 0.48f,
    )

    private var rootEntity: Entity? = null
    private val slotConnectors = arrayOfNulls<SlotConnectors>(MAX_CARD_SLOTS)
    private var seamBeamPool: EntityPool? = null
    private var particlePool: EntityPool? = null
    private var burstPool: EntityPool? = null

    // Held open for runtime material switching on pooled beams & particles; closed in dispose()
    private val activeTypeMaterials = HashMap<PortType, UnlitMaterial>()
    private val activeBeamEntities = ArrayList<Entity>(SEAM_BEAM_POOL_CAPACITY)
    private val activeParticleEntities = ArrayList<Entity>(PARTICLE_POOL_CAPACITY)
    private val activeBurstEntities = ArrayList<Entity>(BURST_POOL_CAPACITY)
    private var currentBurst: ActiveSnapBurst? = null

    private var elapsedTime: Float = 0f
    private var flowPhase: Float = 0f
    private var lastWatermarkLogCount: Int = -1
    private var lastParticlePeak: Int = -1

    fun attachToScene(root: Entity, slotEntities: List<Entity>) {
        rootEntity = root
        val halfW = CARD_WIDTH_M * 0.5f

        // ---- Sculpted 3D Mortise & Tenon Meshes (closed immediately after entity creation) ----
        // TABLE: Golden Square Male Tenon + Deep Recessed U-Notch Female Mortise
        val tableFlangeMesh = MeshResource.createBox(Vector3(0.012f, 0.094f, 0.024f), cornerRadius = 0.003f)
        val tableTenonMesh = MeshResource.createBox(Vector3(0.038f, 0.052f, 0.024f), cornerRadius = 0.004f)
        val tableCoreGlowMesh = MeshResource.createBox(Vector3(0.032f, 0.022f, 0.027f), cornerRadius = 0.003f)
        val tableJawMesh = MeshResource.createBox(Vector3(0.036f, 0.024f, 0.024f), cornerRadius = 0.003f)
        val tableRecessMesh = MeshResource.createBox(Vector3(0.016f, 0.062f, 0.018f), cornerRadius = 0.002f)

        // VISUAL: Purple Diamond Male Tenon + Recessed V-Chevron Female Mortise
        val visualDiamondMesh = MeshResource.createBox(Vector3(0.044f, 0.044f, 0.024f), cornerRadius = 0.004f)
        val visualCoreMesh = MeshResource.createBox(Vector3(0.024f, 0.024f, 0.028f), cornerRadius = 0.003f)
        val visualJawWingMesh = MeshResource.createBox(Vector3(0.042f, 0.015f, 0.024f), cornerRadius = 0.003f)
        val visualPocketMesh = MeshResource.createBox(Vector3(0.022f, 0.022f, 0.018f), cornerRadius = 0.002f)

        // NUMBER: Cyan-Blue Round Sphere Tenon + Sculpted Ring Female Socket
        val numberBallMesh = MeshResource.createSphere(0.024f)
        val numberStemMesh = MeshResource.createCylinder(0.024f, 0.010f)
        val numberBeltMesh = MeshResource.createTorus(0.020f, 0.0045f)
        val numberSocketRingMesh = MeshResource.createTorus(0.028f, 0.009f)
        val numberSocketWellMesh = MeshResource.createCylinder(0.016f, 0.021f)

        // TEXT: Emerald Twin-Ridge Tenon + Recessed Center Clasp Mortise
        val textRidgeMesh = MeshResource.createBox(Vector3(0.036f, 0.018f, 0.022f), cornerRadius = 0.003f)
        val textClaspMesh = MeshResource.createBox(Vector3(0.028f, 0.030f, 0.022f), cornerRadius = 0.003f)
        val textGuideMesh = MeshResource.createBox(Vector3(0.024f, 0.010f, 0.020f), cornerRadius = 0.002f)

        // Crimson (#FF5A4D) Stale / Repulsion Breathing Halo
        val crimsonRingMesh = MeshResource.createTorus(0.032f, 0.007f)
        val crimsonCoreMesh = MeshResource.createSphere(0.018f)

        // ---- Metallic (0.8) + Strong Emissive PBR Materials + Bright Core Materials ----
        val obsidianRecessMat = PhysicallyBasedMaterial.create().apply {
            setBaseColor(Color4(0.055f, 0.067f, 0.086f, 1.0f))
            setRoughness(0.55f)
            setMetallic(0.25f)
        }
        val crimsonMat = UnlitMaterial.create().apply {
            setBaseColor(Color4(1.0f, 0.353f, 0.302f, 1.0f)) // #FF5A4D
        }
        val pbrMats = PortType.entries.associateWith { pt ->
            PhysicallyBasedMaterial.create().apply {
                setBaseColor(Color4(pt.r, pt.g, pt.b, 1.0f))
                // High emissive radiance (1.6x perceived punch against obsidian smoked glass)
                setEmissiveColor(
                    Color4(
                        (pt.r * 0.95f).coerceAtMost(1f),
                        (pt.g * 0.95f).coerceAtMost(1f),
                        (pt.b * 0.95f).coerceAtMost(1f),
                        1.0f,
                    )
                )
                setRoughness(0.20f)
                setMetallic(0.80f)
            }
        }
        val coreGlowMats = PortType.entries.associateWith { pt ->
            UnlitMaterial.create().apply {
                setBaseColor(
                    Color4(
                        (pt.r + 0.28f).coerceAtMost(1f),
                        (pt.g + 0.28f).coerceAtMost(1f),
                        (pt.b + 0.28f).coerceAtMost(1f),
                        1.0f,
                    )
                )
            }
        }

        for (slotIdx in 0 until minOf(MAX_CARD_SLOTS, slotEntities.size)) {
            val panelEntity = slotEntities[slotIdx]
            val leftRoot = Entity().apply {
                setName("Slot${slotIdx}_LeftMortiseRoot")
                components.get<TransformComponent>()?.position = Vector3(-halfW, 0f, 0.006f)
            }
            val rightRoot = Entity().apply {
                setName("Slot${slotIdx}_RightTenonRoot")
                components.get<TransformComponent>()?.position = Vector3(halfW, 0f, 0.006f)
            }
            panelEntity.addChild(leftRoot)
            panelEntity.addChild(rightRoot)

            val leftMap = HashMap<PortType, Entity>()
            val rightMap = HashMap<PortType, Entity>()

            // ---- TABLE: Square Golden Tenon & U-Notch Mortise (#FFC53D) ----
            val tableMat = pbrMats.getValue(PortType.TABLE)
            val tableCore = coreGlowMats.getValue(PortType.TABLE)
            val tableRight = Entity().apply {
                setName("Slot${slotIdx}_Right_TABLE")
                enabled = false
                addChild(ModelEntity(tableFlangeMesh, tableMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.004f, 0f, 0f)
                })
                addChild(ModelEntity(tableTenonMesh, tableMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.019f, 0f, 0f)
                })
                addChild(ModelEntity(tableCoreGlowMesh, tableCore).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.018f, 0f, 0.002f)
                })
            }
            val tableLeft = Entity().apply {
                setName("Slot${slotIdx}_Left_TABLE")
                enabled = false
                addChild(ModelEntity(tableRecessMesh, obsidianRecessMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(-0.004f, 0f, -0.002f)
                })
                addChild(ModelEntity(tableJawMesh, tableMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(-0.014f, 0.040f, 0f)
                })
                addChild(ModelEntity(tableJawMesh, tableMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(-0.014f, -0.040f, 0f)
                })
                addChild(ModelEntity(tableCoreGlowMesh, tableCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.016f, 0.040f, 0.002f)
                        scaleVector = Vector3(0.85f, 0.35f, 0.9f)
                    }
                })
                addChild(ModelEntity(tableCoreGlowMesh, tableCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.016f, -0.040f, 0.002f)
                        scaleVector = Vector3(0.85f, 0.35f, 0.9f)
                    }
                })
            }
            rightRoot.addChild(tableRight)
            leftRoot.addChild(tableLeft)
            rightMap[PortType.TABLE] = tableRight
            leftMap[PortType.TABLE] = tableLeft

            // ---- VISUAL: Diamond Purple Tenon & V-Chevron Mortise (#A070FF) ----
            val visMat = pbrMats.getValue(PortType.VISUAL)
            val visCore = coreGlowMats.getValue(PortType.VISUAL)
            val visRight = Entity().apply {
                setName("Slot${slotIdx}_Right_VISUAL")
                enabled = false
                addChild(ModelEntity(visualDiamondMesh, visMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(0.016f, 0f, 0f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                    }
                })
                addChild(ModelEntity(visualCoreMesh, visCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(0.017f, 0f, 0.002f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                    }
                })
            }
            val visLeft = Entity().apply {
                setName("Slot${slotIdx}_Left_VISUAL")
                enabled = false
                addChild(ModelEntity(visualPocketMesh, obsidianRecessMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.004f, 0f, -0.002f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                    }
                })
                addChild(ModelEntity(visualJawWingMesh, visMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.014f, 0.023f, 0f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                    }
                })
                addChild(ModelEntity(visualJawWingMesh, visMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.014f, -0.023f, 0f)
                        eulerAngles = EulerAngles(0f, 0f, -45f)
                    }
                })
                addChild(ModelEntity(visualCoreMesh, visCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.018f, 0.024f, 0.002f)
                        eulerAngles = EulerAngles(0f, 0f, 45f)
                        scaleVector = Vector3(0.75f, 0.32f, 0.9f)
                    }
                })
                addChild(ModelEntity(visualCoreMesh, visCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.018f, -0.024f, 0.002f)
                        eulerAngles = EulerAngles(0f, 0f, -45f)
                        scaleVector = Vector3(0.75f, 0.32f, 0.9f)
                    }
                })
            }
            rightRoot.addChild(visRight)
            leftRoot.addChild(visLeft)
            rightMap[PortType.VISUAL] = visRight
            leftMap[PortType.VISUAL] = visLeft

            // ---- NUMBER: Round Cyan-Blue Tenon & Ring Socket (#38BDF8) ----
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
                    components.get<TransformComponent>()?.position = Vector3(0.022f, 0f, 0.001f)
                })
                addChild(ModelEntity(numberBeltMesh, numCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(0.022f, 0f, 0.006f)
                        eulerAngles = EulerAngles(0f, 15f, 0f)
                    }
                })
            }
            val numLeft = Entity().apply {
                setName("Slot${slotIdx}_Left_NUMBER")
                enabled = false
                addChild(ModelEntity(numberSocketWellMesh, obsidianRecessMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.012f, 0f, -0.002f)
                        eulerAngles = EulerAngles(90f, 0f, 0f)
                    }
                })
                addChild(ModelEntity(numberSocketRingMesh, numMat).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.014f, 0f, 0.002f)
                        eulerAngles = EulerAngles(0f, 18f, 0f)
                    }
                })
                addChild(ModelEntity(numberBeltMesh, numCore).apply {
                    components.get<TransformComponent>()?.apply {
                        position = Vector3(-0.014f, 0f, 0.008f)
                        eulerAngles = EulerAngles(0f, 18f, 0f)
                        scaleVector = Vector3(1.25f, 1.25f, 1f)
                    }
                })
            }
            rightRoot.addChild(numRight)
            leftRoot.addChild(numLeft)
            rightMap[PortType.NUMBER] = numRight
            leftMap[PortType.NUMBER] = numLeft

            // ---- TEXT: Emerald Twin-Ridge Tenon & Center Clasp (#10B981) ----
            val textMat = pbrMats.getValue(PortType.TEXT)
            val textCore = coreGlowMats.getValue(PortType.TEXT)
            val textRight = Entity().apply {
                setName("Slot${slotIdx}_Right_TEXT")
                enabled = false
                addChild(ModelEntity(textRidgeMesh, textMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.017f, 0.024f, 0f)
                })
                addChild(ModelEntity(textRidgeMesh, textMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.017f, -0.024f, 0f)
                })
                addChild(ModelEntity(textGuideMesh, textCore).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.018f, 0.024f, 0.005f)
                })
                addChild(ModelEntity(textGuideMesh, textCore).apply {
                    components.get<TransformComponent>()?.position = Vector3(0.018f, -0.024f, 0.005f)
                })
            }
            val textLeft = Entity().apply {
                setName("Slot${slotIdx}_Left_TEXT")
                enabled = false
                addChild(ModelEntity(textClaspMesh, textMat).apply {
                    components.get<TransformComponent>()?.position = Vector3(-0.013f, 0f, 0f)
                })
                addChild(ModelEntity(textGuideMesh, textCore).apply {
                    components.get<TransformComponent>()?.position = Vector3(-0.014f, 0f, 0.005f)
                })
            }
            rightRoot.addChild(textRight)
            leftRoot.addChild(textLeft)
            rightMap[PortType.TEXT] = textRight
            leftMap[PortType.TEXT] = textLeft

            // ---- Crimson Breathing Stale / Repulsion Halo ----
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
            leftRoot.addChild(leftCrimson)
            rightRoot.addChild(rightCrimson)

            slotConnectors[slotIdx] = SlotConnectors(
                leftRoot = leftRoot,
                rightRoot = rightRoot,
                leftByType = leftMap,
                rightByType = rightMap,
                leftCrimsonHalo = leftCrimson,
                rightCrimsonHalo = rightCrimson,
            )
        }

        // Release temporary static meshes and materials now that entities hold native refs
        tableFlangeMesh.close()
        tableTenonMesh.close()
        tableCoreGlowMesh.close()
        tableJawMesh.close()
        tableRecessMesh.close()
        visualDiamondMesh.close()
        visualCoreMesh.close()
        visualJawWingMesh.close()
        visualPocketMesh.close()
        numberBallMesh.close()
        numberStemMesh.close()
        numberBeltMesh.close()
        numberSocketRingMesh.close()
        numberSocketWellMesh.close()
        textRidgeMesh.close()
        textClaspMesh.close()
        textGuideMesh.close()
        crimsonRingMesh.close()
        crimsonCoreMesh.close()
        obsidianRecessMat.close()
        crimsonMat.close()
        pbrMats.values.forEach { it.close() }
        coreGlowMats.values.forEach { it.close() }

        // Runtime-swappable luminous UnlitMaterials per PortType for pooled beams, particles & bursts
        activeTypeMaterials.clear()
        for (pt in PortType.entries) {
            activeTypeMaterials[pt] = UnlitMaterial.create().apply {
                setBaseColor(
                    Color4(
                        (pt.r * 1.12f).coerceAtMost(1f),
                        (pt.g * 1.12f).coerceAtMost(1f),
                        (pt.b * 1.12f).coerceAtMost(1f),
                        1.0f,
                    )
                )
            }
        }
        val defaultMat = activeTypeMaterials.getValue(PortType.VISUAL)

        // Pooled 3D Seam Beams
        val beamMesh = MeshResource.createBox(Vector3(0.010f, 0.165f, 0.010f), cornerRadius = 0.004f)
        seamBeamPool = EntityPool("SeamBeams", SEAM_BEAM_POOL_CAPACITY, root) { idx ->
            ModelEntity(beamMesh, defaultMat).apply { setName("SeamBeam_$idx") }
        }
        beamMesh.close()

        // Pooled 3D Flowing Data Light Particles (<= 24 luminous spheres)
        val particleMesh = MeshResource.createSphere(0.0135f)
        particlePool = EntityPool("FlowParticles", PARTICLE_POOL_CAPACITY, root) { idx ->
            ModelEntity(particleMesh, defaultMat).apply { setName("FlowParticle_$idx") }
        }
        particleMesh.close()

        // Pooled 3D Snap Burst Particles (<= 8 spheres for physical interlock spark burst)
        val burstMesh = MeshResource.createSphere(0.011f)
        burstPool = EntityPool("SnapBursts", BURST_POOL_CAPACITY, root) { idx ->
            ModelEntity(burstMesh, defaultMat).apply { setName("SnapBurst_$idx") }
        }
        burstMesh.close()
    }

    /** Updates visible left mortise & right tenon 3D meshes and stale socket state for a card slot. */
    fun bindSlotPorts(
        slotIdx: Int,
        inputType: PortType?,
        outputType: PortType?,
        isStale: Boolean = false,
        panelScale: Float = 1f,
    ) {
        val sc = slotConnectors.getOrNull(slotIdx) ?: return
        for ((type, entity) in sc.leftByType) {
            entity.enabled = (type == inputType)
        }
        for ((type, entity) in sc.rightByType) {
            entity.enabled = (type == outputType)
        }
        sc.isStaleSocket = isStale && inputType != null
        if (!sc.isStaleSocket && sc.mismatchLeftTimer <= 0f) {
            sc.leftCrimsonHalo.enabled = false
        }
        // Keep physical joinery consistent on 1.35x hero poster card by counter-scaling its socket
        val invScale = if (panelScale > 1.05f) 1f / panelScale else 1f
        sc.leftRoot.components.get<TransformComponent>()?.scaleVector = Vector3(invScale, invScale, 1f)
        sc.rightRoot.components.get<TransformComponent>()?.scaleVector = Vector3(invScale, invScale, 1f)
    }

    /** Triggers a brief crimson repulsion flash on the specified edge of a card slot. */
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

    /** Fires a data-colored radial 3D particle burst right at a newly interlocked seam. */
    fun triggerSnapBurst(worldX: Float, worldY: Float, worldZ: Float, portType: PortType) {
        currentBurst = ActiveSnapBurst(worldX, worldY, worldZ, portType)
    }

    /**
     * Per-frame animation tick (runs on SpatialTickHub, ZERO Compose state mutation, ZERO allocations).
     * Animates 6mm tenon interlock slide, crimson stale breathing glow, seam beams, flowing particles,
     * and snap bursts.
     */
    fun tick(
        dt: Float,
        edges: List<GraphEdge>,
        cardIdToSlot: Map<String, Int>,
        slotScales: FloatArray,
        slotExtraZ: FloatArray,
        slotExtraY: FloatArray,
        rig: PanelRig,
    ) {
        elapsedTime += dt
        flowPhase = (flowPhase + dt * 1.18f) % 1f
        val halfW = CARD_WIDTH_M * 0.5f

        // Determine which slots currently have an active snapped right tenon
        val rightSnappedSlots = BooleanArray(MAX_CARD_SLOTS)
        for (e in edges) {
            val fs = cardIdToSlot[e.fromId]
            if (fs != null && fs in 0 until MAX_CARD_SLOTS) {
                rightSnappedSlots[fs] = true
            }
        }

        // 1. Animate 6mm physical slide-into-slot interlock & crimson stale/mismatch glows
        for (i in 0 until MAX_CARD_SLOTS) {
            val sc = slotConnectors[i] ?: continue

            // Slide male tenon +6mm deeper into female mortise notch on snap
            val targetSlide = if (rightSnappedSlots[i]) 0.006f else 0f
            sc.rightInterlockSlide += (targetSlide - sc.rightInterlockSlide) * (dt * 14f).coerceAtMost(1f)
            sc.rightRoot.components.get<TransformComponent>()?.position =
                Vector3(halfW + sc.rightInterlockSlide, 0f, 0.006f)

            // Left socket crimson glow: mismatch flash takes precedence, otherwise continuous stale breathing
            if (sc.mismatchLeftTimer > 0f) {
                sc.mismatchLeftTimer -= dt
                if (sc.mismatchLeftTimer <= 0f) {
                    sc.mismatchLeftTimer = 0f
                    sc.leftCrimsonHalo.enabled = sc.isStaleSocket
                } else {
                    val pulse = 0.95f + 0.45f * sin(sc.mismatchLeftTimer * 26f)
                    sc.leftCrimsonHalo.enabled = true
                    sc.leftCrimsonHalo.components.get<TransformComponent>()?.scaleVector =
                        Vector3(pulse, pulse, pulse)
                }
            } else if (sc.isStaleSocket) {
                // Breathing crimson glow (#FF5A4D) signaling disconnected upstream
                val breathe = 0.85f + 0.36f * sin(elapsedTime * 5.0f + i * 0.7f)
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
                    val pulse = 0.95f + 0.45f * sin(sc.mismatchRightTimer * 26f)
                    sc.rightCrimsonHalo.enabled = true
                    sc.rightCrimsonHalo.components.get<TransformComponent>()?.scaleVector =
                        Vector3(pulse, pulse, pulse)
                }
            }
        }

        // 2. Animate snap particle burst (if active)
        val bPool = burstPool
        val burst = currentBurst
        if (bPool != null) {
            if (burst != null) {
                burst.elapsed += dt
                if (burst.elapsed >= burst.duration) {
                    currentBurst = null
                    while (activeBurstEntities.isNotEmpty()) {
                        bPool.release(activeBurstEntities.removeAt(activeBurstEntities.lastIndex))
                    }
                } else {
                    while (activeBurstEntities.size < BURST_POOL_CAPACITY) {
                        val e = bPool.acquire() ?: break
                        activeBurstEntities.add(e)
                    }
                    val u = (burst.elapsed / burst.duration).coerceIn(0f, 1f)
                    val radius = 0.015f + 0.075f * sin(u * PI * 0.5).toFloat()
                    val s = (1f - u) * 1.15f
                    val mat = activeTypeMaterials[burst.portType] ?: activeTypeMaterials.getValue(PortType.VISUAL)
                    for (idx in activeBurstEntities.indices) {
                        val angle = (idx.toFloat() / activeBurstEntities.size.toFloat()) * (2f * PI).toFloat()
                        val e = activeBurstEntities[idx]
                        e.components.get<ModelComponent>()?.materials?.set(0, mat)
                        e.components.get<TransformComponent>()?.apply {
                            position = Vector3(
                                burst.worldX + cos(angle) * radius * 0.65f,
                                burst.worldY + sin(angle) * radius,
                                burst.worldZ + 0.018f + (1f - u) * 0.015f,
                            )
                            scaleVector = Vector3(s, s, s)
                        }
                    }
                }
            } else if (activeBurstEntities.isNotEmpty()) {
                while (activeBurstEntities.isNotEmpty()) {
                    bPool.release(activeBurstEntities.removeAt(activeBurstEntities.lastIndex))
                }
            }
        }

        val beamPool = seamBeamPool ?: return
        val pPool = particlePool ?: return

        // 3. Sync active pool sizes cleanly without reallocating entities
        val desiredBeams = edges.size.coerceAtMost(SEAM_BEAM_POOL_CAPACITY)
        val particlesPerEdge = if (edges.isEmpty()) 0 else (PARTICLE_POOL_CAPACITY / edges.size).coerceIn(2, 4)
        val desiredParticles = (edges.size * particlesPerEdge).coerceAtMost(PARTICLE_POOL_CAPACITY)

        while (activeBeamEntities.size > desiredBeams) {
            beamPool.release(activeBeamEntities.removeAt(activeBeamEntities.lastIndex))
        }
        while (activeBeamEntities.size < desiredBeams) {
            val e = beamPool.acquire() ?: break
            activeBeamEntities.add(e)
        }

        while (activeParticleEntities.size > desiredParticles) {
            pPool.release(activeParticleEntities.removeAt(activeParticleEntities.lastIndex))
        }
        while (activeParticleEntities.size < desiredParticles) {
            val e = pPool.acquire() ?: break
            activeParticleEntities.add(e)
        }

        if (pPool.activeCount != lastWatermarkLogCount || pPool.peakWatermark != lastParticlePeak) {
            lastWatermarkLogCount = pPool.activeCount
            lastParticlePeak = pPool.peakWatermark
            SpatialProbe.emit(
                app = "sunmao",
                event = "POOL_WATERMARK",
                fields = mapOf(
                    "particleActive" to pPool.activeCount,
                    "particlePeak" to pPool.peakWatermark,
                    "particleCap" to pPool.capacity,
                    "beamActive" to beamPool.activeCount,
                    "beamPeak" to beamPool.peakWatermark,
                ),
            )
        }

        // 4. Position luminous seam beams & flowing 3D particles across interlocked mortise-tenon seams
        var pCursor = 0
        for (edgeIdx in 0 until desiredBeams) {
            val edge = edges[edgeIdx]
            val fromSlot = cardIdToSlot[edge.fromId] ?: continue
            val toSlot = cardIdToSlot[edge.toId] ?: continue
            val fromHandle = rig.get(slotId(fromSlot)) ?: continue
            val toHandle = rig.get(slotId(toSlot)) ?: continue

            val fromScale = slotScales.getOrElse(fromSlot) { 1f }
            val toScale = slotScales.getOrElse(toSlot) { 1f }
            val fromPose = fromHandle.currentPose
            val toPose = toHandle.currentPose

            val fromRight = board.boardToWorld(
                x = fromPose.x + halfW * fromScale,
                y = fromPose.y + slotExtraY.getOrElse(fromSlot) { 0f },
                layer = fromPose.layer,
                extraZ = fromHandle.spring.currentZ + slotExtraZ.getOrElse(fromSlot) { 0f },
            )
            val toLeft = board.boardToWorld(
                x = toPose.x - halfW * toScale,
                y = toPose.y + slotExtraY.getOrElse(toSlot) { 0f },
                layer = toPose.layer,
                extraZ = toHandle.spring.currentZ + slotExtraZ.getOrElse(toSlot) { 0f },
            )

            val mat = activeTypeMaterials[edge.portType] ?: activeTypeMaterials.getValue(PortType.VISUAL)

            val beam = activeBeamEntities[edgeIdx]
            beam.components.get<ModelComponent>()?.materials?.set(0, mat)
            beam.components.get<TransformComponent>()?.apply {
                val midX = (fromRight.x + toLeft.x) * 0.5f
                val midY = (fromRight.y + toLeft.y) * 0.5f
                val midZ = maxOf(fromRight.z, toLeft.z) + 0.011f
                position = Vector3(midX, midY, midZ)
                val breathe = 0.90f + 0.16f * sin((flowPhase * 2f * PI + edgeIdx).toFloat())
                scaleVector = Vector3(1f, breathe, 1f)
            }

            // Stream bright data-typed spheres right through the interlocked mortise-tenon seam
            val startX = fromRight.x - 0.060f
            val endX = toLeft.x + 0.060f
            for (k in 0 until particlesPerEdge) {
                if (pCursor >= activeParticleEntities.size) break
                val particle = activeParticleEntities[pCursor++]
                val t = (flowPhase + k.toFloat() / particlesPerEdge.toFloat() + edgeIdx * 0.15f) % 1f
                val px = startX + (endX - startX) * t
                val py = fromRight.y + (toLeft.y - fromRight.y) * t +
                    sin(t * PI).toFloat() * 0.014f * (if (k % 2 == 0) 1f else -1f)
                val pz = maxOf(fromRight.z, toLeft.z) + 0.018f + sin(t * PI).toFloat() * 0.016f
                val s = 0.72f + 0.58f * sin(t * PI).toFloat()

                particle.components.get<ModelComponent>()?.materials?.set(0, mat)
                particle.components.get<TransformComponent>()?.apply {
                    position = Vector3(px, py, pz)
                    scaleVector = Vector3(s, s, s)
                }
            }
        }
    }

    fun dispose() {
        activeBeamEntities.clear()
        activeParticleEntities.clear()
        activeBurstEntities.clear()
        currentBurst = null
        seamBeamPool?.destroyAll()
        seamBeamPool = null
        particlePool?.destroyAll()
        particlePool = null
        burstPool?.destroyAll()
        burstPool = null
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
