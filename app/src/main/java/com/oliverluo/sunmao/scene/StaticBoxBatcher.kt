package com.oliverluo.sunmao.scene

import java.nio.ByteBuffer

/**
 * Pure-Kotlin multi-submesh static axis-aligned box batcher for PICO Spatial SDK RawMesh.
 *
 * Merges static decorative box assemblies (such as the 25-piece Carved Walnut Display Plinth and
 * each 4-piece Lu Ban Burr bar) into a SINGLE multi-material MeshResource with exact outward CCW
 * face normals, interleaved POSITION(FLOAT3) + NORMAL(FLOAT3) + UV0(FLOAT2) + COLOR(FLOAT4)
 * (stride = 48 bytes), UShort indices, and tight bounding boxes — cutting folded-scene active
 * entities from ~69 down to ~27 with zero Android/ECS dependencies (100% JVM unit-testable).
 */
internal data class BoxPartSpec(
    val centerX: Float,
    val centerY: Float,
    val centerZ: Float,
    val sizeX: Float,
    val sizeY: Float,
    val sizeZ: Float,
)

internal data class SubMeshRange(
    val name: String,
    val materialIndex: Int,
    val indexOffset: Int,
    val indexCount: Int,
)

internal data class BatchedStaticBoxMesh(
    val vertices: FloatArray, // 12 floats per vertex: px,py,pz, nx,ny,nz, u,v, r,g,b,a
    val indices: ShortArray,
    val vertexCount: Int,
    val indexCount: Int,
    val subMeshes: List<SubMeshRange>,
    val boundsCenterX: Float,
    val boundsCenterY: Float,
    val boundsCenterZ: Float,
    val boundsHalfX: Float,
    val boundsHalfY: Float,
    val boundsHalfZ: Float,
) {
    fun writeVerticesTo(buf: ByteBuffer) {
        var byteOff = 0
        for (i in vertices.indices) {
            buf.putFloat(byteOff, vertices[i])
            byteOff += 4
        }
    }

    fun writeIndicesTo(buf: ByteBuffer) {
        var byteOff = 0
        for (i in indices.indices) {
            buf.putShort(byteOff, indices[i])
            byteOff += 2
        }
    }
}

internal object StaticBoxBatchBuilder {
    const val VERTEX_STRIDE_BYTES: Int = 48
    const val FLOATS_PER_VERTEX: Int = 12
    const val OFF_POS: Int = 0
    const val OFF_NRM: Int = 12
    const val OFF_UV0: Int = 24
    const val OFF_COL: Int = 32
    const val VERTS_PER_BOX: Int = 24
    const val INDICES_PER_BOX: Int = 36

    /**
     * Builds a single static multi-submesh batch from material-grouped box lists.
     * Each group entry is `(subMeshName, materialIndex, boxes)`.
     */
    fun build(groups: List<Triple<String, Int, List<BoxPartSpec>>>): BatchedStaticBoxMesh {
        var totalBoxes = 0
        for (g in groups) totalBoxes += g.third.size
        require(totalBoxes > 0) { "StaticBoxBatchBuilder requires at least 1 box" }
        val vertexCount = totalBoxes * VERTS_PER_BOX
        require(vertexCount <= 65_535) { "Vertex count $vertexCount exceeds UNSIGNED_SHORT range" }
        val indexCount = totalBoxes * INDICES_PER_BOX

        val vertices = FloatArray(vertexCount * FLOATS_PER_VERTEX)
        val indices = ShortArray(indexCount)
        val subMeshes = ArrayList<SubMeshRange>(groups.size)

        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        var vCursor = 0
        var iCursor = 0

        for ((name, matIdx, boxes) in groups) {
            if (boxes.isEmpty()) continue
            val startIdx = iCursor
            for (b in boxes) {
                val hx = b.sizeX * 0.5f
                val hy = b.sizeY * 0.5f
                val hz = b.sizeZ * 0.5f
                val x0 = b.centerX - hx
                val x1 = b.centerX + hx
                val y0 = b.centerY - hy
                val y1 = b.centerY + hy
                val z0 = b.centerZ - hz
                val z1 = b.centerZ + hz

                if (x0 < minX) minX = x0
                if (x1 > maxX) maxX = x1
                if (y0 < minY) minY = y0
                if (y1 > maxY) maxY = y1
                if (z0 < minZ) minZ = z0
                if (z1 > maxZ) maxZ = z1

                // +Z front face (normal 0, 0, +1), CCW looking from +Z
                vCursor = emitQuad(
                    vertices, indices, vCursor, iCursor,
                    x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1,
                    0f, 0f, 1f,
                )
                iCursor += 6

                // -Z back face (normal 0, 0, -1), CCW looking from -Z
                vCursor = emitQuad(
                    vertices, indices, vCursor, iCursor,
                    x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0,
                    0f, 0f, -1f,
                )
                iCursor += 6

                // +X right face (normal +1, 0, 0), CCW looking from +X
                vCursor = emitQuad(
                    vertices, indices, vCursor, iCursor,
                    x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1,
                    1f, 0f, 0f,
                )
                iCursor += 6

                // -X left face (normal -1, 0, 0), CCW looking from -X
                vCursor = emitQuad(
                    vertices, indices, vCursor, iCursor,
                    x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0,
                    -1f, 0f, 0f,
                )
                iCursor += 6

                // +Y top face (normal 0, +1, 0), CCW looking from +Y
                vCursor = emitQuad(
                    vertices, indices, vCursor, iCursor,
                    x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0,
                    0f, 1f, 0f,
                )
                iCursor += 6

                // -Y bottom face (normal 0, -1, 0), CCW looking from -Y
                vCursor = emitQuad(
                    vertices, indices, vCursor, iCursor,
                    x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1,
                    0f, -1f, 0f,
                )
                iCursor += 6
            }
            subMeshes.add(
                SubMeshRange(
                    name = name,
                    materialIndex = matIdx,
                    indexOffset = startIdx,
                    indexCount = iCursor - startIdx,
                )
            )
        }

        return BatchedStaticBoxMesh(
            vertices = vertices,
            indices = indices,
            vertexCount = vCursor,
            indexCount = iCursor,
            subMeshes = subMeshes,
            boundsCenterX = (minX + maxX) * 0.5f,
            boundsCenterY = (minY + maxY) * 0.5f,
            boundsCenterZ = (minZ + maxZ) * 0.5f,
            boundsHalfX = ((maxX - minX) * 0.5f).coerceAtLeast(0.01f),
            boundsHalfY = ((maxY - minY) * 0.5f).coerceAtLeast(0.01f),
            boundsHalfZ = ((maxZ - minZ) * 0.5f).coerceAtLeast(0.01f),
        )
    }

    /** Builds the 25-box Carved Walnut Display Plinth grouped by its 5 PBR materials. */
    fun buildWalnutPlinthBatch(): BatchedStaticBoxMesh {
        // Material indices: 0 = deepWalnut, 1 = brushedBrass, 2 = rosewood, 3 = ebonyDeck, 4 = cedar
        val deepWalnut = listOf(
            BoxPartSpec(0f, 0.042f, 0f, 0.38f, 0.060f, 0.38f),  // wide tiered walnut base
            BoxPartSpec(0f, 0.522f, 0f, 0.24f, 0.780f, 0.24f),  // central carved walnut shaft
            BoxPartSpec(0f, 1.040f, 0f, 0.42f, 0.042f, 0.42f),  // beveled walnut top display deck
        )
        val brushedBrass = ArrayList<BoxPartSpec>(12).apply {
            add(BoxPartSpec(0f, 0.079f, 0f, 0.348f, 0.014f, 0.348f))   // base brass collar
            val corners = arrayOf(-0.118f to -0.118f, 0.118f to -0.118f, -0.118f to 0.118f, 0.118f to 0.118f)
            for ((cx, cz) in corners) {
                add(BoxPartSpec(cx * 1.12f, 0.522f, cz * 1.12f, 0.011f, 0.720f, 0.011f)) // vertical mortise brass strips
            }
            add(BoxPartSpec(0f, 0.914f, 0f, 0.372f, 0.012f, 0.372f))   // lower capital collar
            add(BoxPartSpec(0f, 1.016f, 0f, 0.372f, 0.012f, 0.372f))   // upper capital collar
            // 4 side dovetail brass keys (original 0.026 x 0.018 x 0.010 rotated 90 deg Y -> 0.010 x 0.018 x 0.026)
            for (sx in floatArrayOf(-0.182f, 0.182f)) {
                add(BoxPartSpec(sx, 0.965f, 0.11f, 0.010f, 0.018f, 0.026f))
                add(BoxPartSpec(sx, 0.965f, -0.11f, 0.010f, 0.018f, 0.026f))
            }
            add(BoxPartSpec(0f, 1.061f, 0f, 0.354f, 0.006f, 0.354f))   // top brass rim
        }
        val rosewood = ArrayList<BoxPartSpec>(6).apply {
            add(BoxPartSpec(0f, 0.109f, 0f, 0.32f, 0.046f, 0.32f))     // lower stepped rosewood moulding
            val corners = arrayOf(-0.118f to -0.118f, 0.118f to -0.118f, -0.118f to 0.118f, 0.118f to 0.118f)
            for ((cx, cz) in corners) {
                add(BoxPartSpec(cx, 0.522f, cz, 0.036f, 0.782f, 0.036f)) // 4 corner rosewood pilasters
            }
            add(BoxPartSpec(0f, 0.965f, 0f, 0.36f, 0.110f, 0.36f))     // upper capital & nameplate apron
        }
        val ebonyDeck = listOf(
            BoxPartSpec(0f, 0.006f, 0f, 0.42f, 0.012f, 0.42f),         // floor-flush foot skirt (y=0..0.012)
            BoxPartSpec(0f, 1.062f, 0f, 0.336f, 0.005f, 0.336f),       // recessed ebony inlay pad
        )
        val cedar = listOf(
            BoxPartSpec(0f, 0.34f, 0f, 0.284f, 0.024f, 0.284f),        // lower dovetail tie-rail
            BoxPartSpec(0f, 0.69f, 0f, 0.284f, 0.024f, 0.284f),        // upper dovetail tie-rail
        )
        return build(
            listOf(
                Triple("plinth_deep_walnut", 0, deepWalnut),
                Triple("plinth_brushed_brass", 1, brushedBrass),
                Triple("plinth_rosewood", 2, rosewood),
                Triple("plinth_ebony_deck", 3, ebonyDeck),
                Triple("plinth_cedar", 4, cedar),
            )
        )
    }

    /** Builds a single 4-box Lu Ban burr bar (0 = wood bar, 1 = fine luminous inlay, 2 = twin metallic end-caps). */
    fun buildLuBanBurrBarBatch(axis: Char): BatchedStaticBoxMesh {
        val (bar, inlay, caps) = when (axis) {
            'X' -> Triple(
                BoxPartSpec(0f, 0f, 0f, 0.132f, 0.025f, 0.025f),
                BoxPartSpec(0f, 0f, 0f, 0.136f, 0.0040f, 0.0265f),
                listOf(
                    BoxPartSpec(0.068f, 0f, 0f, 0.009f, 0.020f, 0.020f),
                    BoxPartSpec(-0.068f, 0f, 0f, 0.009f, 0.020f, 0.020f),
                ),
            )
            'Y' -> Triple(
                BoxPartSpec(0f, 0f, 0f, 0.025f, 0.132f, 0.025f),
                BoxPartSpec(0f, 0f, 0f, 0.0040f, 0.136f, 0.0265f),
                listOf(
                    BoxPartSpec(0f, 0.068f, 0f, 0.020f, 0.009f, 0.020f),
                    BoxPartSpec(0f, -0.068f, 0f, 0.020f, 0.009f, 0.020f),
                ),
            )
            else -> Triple(
                BoxPartSpec(0f, 0f, 0f, 0.025f, 0.025f, 0.132f),
                BoxPartSpec(0f, 0f, 0f, 0.0265f, 0.0040f, 0.136f),
                listOf(
                    BoxPartSpec(0f, 0f, 0.068f, 0.020f, 0.020f, 0.009f),
                    BoxPartSpec(0f, 0f, -0.068f, 0.020f, 0.020f, 0.009f),
                ),
            )
        }
        return build(
            listOf(
                Triple("burr_${axis}_wood", 0, listOf(bar)),
                Triple("burr_${axis}_inlay", 1, listOf(inlay)),
                Triple("burr_${axis}_caps", 2, caps),
            )
        )
    }

    private fun emitQuad(
        verts: FloatArray,
        inds: ShortArray,
        vStart: Int,
        iStart: Int,
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
    ): Int {
        putVertex(verts, vStart, x0, y0, z0, nx, ny, nz, 0f, 0f)
        putVertex(verts, vStart + 1, x1, y1, z1, nx, ny, nz, 1f, 0f)
        putVertex(verts, vStart + 2, x2, y2, z2, nx, ny, nz, 1f, 1f)
        putVertex(verts, vStart + 3, x3, y3, z3, nx, ny, nz, 0f, 1f)

        val b = vStart.toShort()
        val b1 = (vStart + 1).toShort()
        val b2 = (vStart + 2).toShort()
        val b3 = (vStart + 3).toShort()
        inds[iStart] = b
        inds[iStart + 1] = b1
        inds[iStart + 2] = b2
        inds[iStart + 3] = b
        inds[iStart + 4] = b2
        inds[iStart + 5] = b3
        return vStart + 4
    }

    private fun putVertex(
        verts: FloatArray,
        vIdx: Int,
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
    ) {
        val base = vIdx * FLOATS_PER_VERTEX
        verts[base] = x
        verts[base + 1] = y
        verts[base + 2] = z
        verts[base + 3] = nx
        verts[base + 4] = ny
        verts[base + 5] = nz
        verts[base + 6] = u
        verts[base + 7] = v
        verts[base + 8] = 1f
        verts[base + 9] = 1f
        verts[base + 10] = 1f
        verts[base + 11] = 1f
    }
}
