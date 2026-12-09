package com.lumenchord.pianoweave.ui.components.developer

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Maxwell as a real 3D model, built here from ellipsoids and cones (no model file, no 3D library): the black loaf of
 * a cat, paws tucked under, a small head at the front with a white chin and bib, narrow grey-green eyes, a dark nose
 * and long white whiskers. [angleDegrees] turns him about his upright axis;
 * he is seen from a little above, lit from the upper left, smooth-shaded.
 */
@Composable
fun Maxwell(glow: Color, modifier: Modifier = Modifier, angleDegrees: Float = 0f) {
    val renderer = remember { MaxwellRenderer() }
    Canvas(modifier) {
        val center = Offset(size.width / 2, size.height * 0.55f)
        drawCircle(
            Brush.radialGradient(listOf(glow.copy(alpha = 0.45f), Color.Transparent), center = center, radius = size.minDimension * 0.55f),
            radius = size.minDimension * 0.55f,
            center = center
        )
        // A soft shadow under his paws
        val shadowW = size.minDimension * 0.62f
        val shadowH = size.minDimension * 0.12f
        drawOval(
            Brush.radialGradient(
                listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                center = Offset(size.width / 2, size.height * 0.86f),
                radius = shadowW / 2
            ),
            topLeft = Offset(size.width / 2 - shadowW / 2, size.height * 0.86f - shadowH / 2),
            size = Size(shadowW, shadowH)
        )
        drawIntoCanvas { canvas ->
            renderer.draw(canvas.nativeCanvas, size.width, size.height, angleDegrees)
        }
    }
}

/** Triangles, unrolled: 9 floats each (three x, y, z), with a normal and a base colour for each corner. */
private class Mesh(val positions: FloatArray, val normals: FloatArray, val colors: IntArray) {
    val triangles get() = colors.size / 3
}

private class MeshBuilder {
    private val positions = ArrayList<Float>()
    private val normals = ArrayList<Float>()
    private val colors = ArrayList<Int>()

    /**
     * One triangle, wound so its face points away from [inside]; corner normals given, or the face's own, and
     * corner colours given (patches then blend at their edges instead of stepping), or [color] for all three.
     */
    private fun triangle(
        a: FloatArray, b: FloatArray, c: FloatArray, inside: FloatArray, color: Int,
        na: FloatArray? = null, nb: FloatArray? = null, nc: FloatArray? = null,
        ca: Int = color, cb: Int = color, cc: Int = color
    ) {
        val n = cross(sub(b, a), sub(c, a))
        val centroid = floatArrayOf((a[0] + b[0] + c[0]) / 3, (a[1] + b[1] + c[1]) / 3, (a[2] + b[2] + c[2]) / 3)
        val outward = dot(n, sub(centroid, inside)) >= 0
        val face = normalize(if (outward) n else floatArrayOf(-n[0], -n[1], -n[2]))
        val corners = if (outward) listOf(Triple(a, na, ca), Triple(b, nb, cb), Triple(c, nc, cc))
        else listOf(Triple(a, na, ca), Triple(c, nc, cc), Triple(b, nb, cb))
        for ((v, vn, vc) in corners) {
            v.forEach { positions.add(it) }
            (vn ?: face).forEach { normals.add(it) }
            colors.add(vc)
        }
    }

    /** An ellipsoid; [colorAt] picks each corner's colour from where it is, for patches like the white chest. */
    fun ellipsoid(
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        segments: Int, rings: Int,
        colorAt: (x: Float, y: Float, z: Float) -> Int
    ) {
        val center = floatArrayOf(cx, cy, cz)
        fun point(ring: Int, seg: Int): FloatArray {
            val theta = PI * ring / rings
            val phi = 2 * PI * seg / segments
            return floatArrayOf(
                cx + (rx * sin(theta) * cos(phi)).toFloat(),
                cy + (ry * cos(theta)).toFloat(),
                cz + (rz * sin(theta) * sin(phi)).toFloat()
            )
        }
        // The surface's own normal, so neighbouring triangles shade into each other
        fun normal(p: FloatArray) =
            normalize(floatArrayOf((p[0] - cx) / (rx * rx), (p[1] - cy) / (ry * ry), (p[2] - cz) / (rz * rz)))
        for (ring in 0 until rings) for (seg in 0 until segments) {
            val a = point(ring, seg)
            val b = point(ring + 1, seg)
            val c = point(ring + 1, seg + 1)
            val d = point(ring, seg + 1)
            fun col(p: FloatArray) = colorAt(p[0], p[1], p[2])
            if (ring != 0) triangle(a, b, d, center, 0, normal(a), normal(b), normal(d), col(a), col(b), col(d))
            if (ring != rings - 1) triangle(b, c, d, center, 0, normal(b), normal(c), normal(d), col(b), col(c), col(d))
        }
    }

    /** A cone from a round base to [apex], capped; flat-shaded, for crisp ear edges. */
    fun cone(base: FloatArray, apex: FloatArray, radius: Float, segments: Int, color: Int, depth: Float = 1f) {
        val axis = normalize(sub(apex, base))
        // Two directions across the axis
        val helper = if (abs(axis[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
        val u = normalize(cross(axis, helper))
        val v = cross(axis, u)
        val inside = floatArrayOf((base[0] + apex[0]) / 2, (base[1] + apex[1]) / 2, (base[2] + apex[2]) / 2)
        fun rim(i: Int): FloatArray {
            val a = 2 * PI * i / segments
            val cu = (cos(a) * radius).toFloat()
            val sv = (sin(a) * radius * depth).toFloat()
            return floatArrayOf(base[0] + u[0] * cu + v[0] * sv, base[1] + u[1] * cu + v[1] * sv, base[2] + u[2] * cu + v[2] * sv)
        }
        for (i in 0 until segments) {
            triangle(rim(i), rim(i + 1), apex, inside, color)
            triangle(rim(i + 1), rim(i), base, inside, color)
        }
    }

    fun build() = Mesh(positions.toFloatArray(), normals.toFloatArray(), colors.toIntArray())
}

private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
private fun cross(a: FloatArray, b: FloatArray) =
    floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
private fun normalize(a: FloatArray): FloatArray {
    val l = sqrt(dot(a, a)).coerceAtLeast(1e-6f)
    return floatArrayOf(a[0] / l, a[1] / l, a[2] / l)
}

private val FUR = Color(0xFF17161A).toArgb()
private val WHITE = Color(0xFFF2F0EB).toArgb()
private val NOSE = Color(0xFF2B2326).toArgb()
private val EAR_INSIDE = Color(0xFF3A2A2E).toArgb()
private val EYE = Color(0xFF9FB08A).toArgb()
private val PUPIL = Color(0xFF060606).toArgb()
private val GLINT = Color(0xFFFFFFFF).toArgb()

// Where his face is: the head's centre and size, shared by the head, its patches and the whiskers
private const val HEAD_Y = 0.33f
private const val HEAD_Z = 0.78f
private const val HEAD_RX = 0.43f
private const val HEAD_RY = 0.38f
private const val HEAD_RZ = 0.36f

/** A point on the front of the head at (x, y): its z, [proud] off the surface. */
private fun faceZ(x: Float, y: Float, proud: Float = 0f): Float {
    val sx = x / HEAD_RX; val sy = (y - HEAD_Y) / HEAD_RY
    return HEAD_Z + HEAD_RZ * sqrt((1f - sx * sx - sy * sy).coerceAtLeast(0f)) + proud
}

/**
 * The model, as in the famous clip: a black loaf with his paws tucked under (no legs, no tail to be seen), a small
 * head low at the front, a white chin and bib, two white toes peeping out, a dark nose, narrow grey-green eyes.
 * Units about his body's half-width: y up, z out of his face (toward the viewer at angle 0), resting at y ≈ -0.5.
 */
private val maxwellMesh: Mesh by lazy {
    MeshBuilder().apply {
        // The loaf: long, low and round
        ellipsoid(0f, 0.02f, -0.06f, 0.64f, 0.53f, 0.9f, 44, 26) { _, _, _ -> FUR }
        // Chest under the chin, a white bib down the middle
        ellipsoid(0f, -0.14f, 0.76f, 0.34f, 0.36f, 0.22f, 28, 18) { x, y, z ->
            if (z > 0.8f && abs(x) < 0.15f - (y + 0.1f).coerceAtLeast(0f) * 0.2f) WHITE else FUR
        }
        // Two white toes peeping out in front
        for (sx in listOf(-1f, 1f)) {
            ellipsoid(sx * 0.11f, -0.46f, 0.9f, 0.09f, 0.055f, 0.11f, 14, 8) { _, _, _ -> WHITE }
        }
        // Head: low at the front, a little wider than tall
        ellipsoid(0f, HEAD_Y, HEAD_Z, HEAD_RX, HEAD_RY, HEAD_RZ, 36, 24) { _, _, _ -> FUR }
        // Cheeks, so the face widens toward the jaw
        for (sx in listOf(-1f, 1f)) {
            ellipsoid(sx * 0.23f, HEAD_Y - 0.14f, HEAD_Z + 0.11f, 0.2f, 0.17f, 0.21f, 16, 10) { _, _, _ -> FUR }
        }
        // Muzzle: black on top, the mouth and chin white
        for (sx in listOf(-1f, 1f)) {
            val mx = sx * 0.075f; val my = HEAD_Y - 0.15f
            ellipsoid(mx, my, faceZ(mx, my, -0.05f), 0.105f, 0.08f, 0.085f, 16, 10) { _, y, _ ->
                if (y < HEAD_Y - 0.16f) WHITE else FUR
            }
        }
        ellipsoid(0f, HEAD_Y - 0.27f, faceZ(0f, HEAD_Y - 0.27f, -0.1f), 0.12f, 0.085f, 0.095f, 14, 8) { _, _, _ -> WHITE }
        // Nose: small and dark
        ellipsoid(0f, HEAD_Y - 0.085f, faceZ(0f, HEAD_Y - 0.085f, 0.005f), 0.048f, 0.032f, 0.028f, 12, 8) { _, _, _ -> NOSE }
        // Eyes: narrow, grey-green, tall pupils, a glint
        for (sx in listOf(-1f, 1f)) {
            val ex = sx * 0.17f; val ey = HEAD_Y + 0.05f
            val ez = faceZ(ex, ey, -0.035f)
            ellipsoid(ex, ey, ez, 0.085f, 0.058f, 0.05f, 16, 10) { _, _, _ -> EYE }
            ellipsoid(ex, ey, ez + 0.04f, 0.026f, 0.05f, 0.014f, 12, 8) { _, _, _ -> PUPIL }
            ellipsoid(ex - sx * 0.025f, ey + 0.022f, ez + 0.052f, 0.014f, 0.014f, 0.007f, 8, 5) { _, _, _ -> GLINT }
        }
        // Ears: big, upright, pointed, black, barely lighter inside
        for (sx in listOf(-1f, 1f)) {
            cone(floatArrayOf(sx * 0.25f, HEAD_Y + 0.22f, HEAD_Z - 0.02f), floatArrayOf(sx * 0.36f, HEAD_Y + 0.58f, HEAD_Z - 0.06f), 0.16f, 14, FUR, depth = 0.5f)
            cone(floatArrayOf(sx * 0.25f, HEAD_Y + 0.25f, HEAD_Z + 0.04f), floatArrayOf(sx * 0.345f, HEAD_Y + 0.5f, HEAD_Z - 0.01f), 0.095f, 12, EAR_INSIDE, depth = 0.3f)
        }
    }.build()
}

/** Whiskers: three a side, long and white, from the muzzle outward, drooping a little. Pairs of 3D points. */
private val whiskers: FloatArray by lazy {
    val out = ArrayList<Float>()
    for (sx in listOf(-1f, 1f)) for (k in 0..2) {
        val y0 = HEAD_Y - 0.14f - k * 0.035f
        val x0 = sx * 0.14f
        val z0 = faceZ(x0, y0, 0.01f)
        val x1 = sx * 0.64f
        val y1 = y0 + 0.03f - k * 0.08f
        val z1 = z0 - 0.06f + k * 0.03f
        out += listOf(x0, y0, z0, x1, y1, z1)
    }
    out.toFloatArray()
}

/** Turns, lights, sorts and draws the mesh; buffers kept between frames. */
private class MaxwellRenderer {
    private val mesh = maxwellMesh
    private val n = mesh.triangles
    private val projected = FloatArray(n * 6)
    private val shaded = IntArray(n * 3)
    private val depth = FloatArray(n)
    private val visible = BooleanArray(n)
    private val order = Array(n) { it }
    private val outVerts = FloatArray(n * 6)
    private val outColors = IntArray(n * 3)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val path = android.graphics.Path()

    fun draw(canvas: AndroidCanvas, width: Float, height: Float, angleDegrees: Float) {
        val yaw = angleDegrees * PI.toFloat() / 180f
        val pitch = 0.28f // seen from a little above
        val cy = cos(yaw); val sy = sin(yaw)
        val cp = cos(pitch); val sp = sin(pitch)
        val camera = 4.2f
        val scale = minOf(width, height) * 0.34f * camera // a unit at the middle spans 0.34 of the size
        val ox = width / 2; val oy = height * 0.55f
        // Light from the upper left, in front
        val l = normalize(floatArrayOf(-0.45f, 0.65f, 0.62f))
        val lx = l[0]; val ly = l[1]; val lz = l[2]

        val p = mesh.positions
        val nn = mesh.normals
        val tx = FloatArray(3); val ty = FloatArray(3); val tz = FloatArray(3)
        for (t in 0 until n) {
            for (k in 0 until 3) {
                val i = t * 9 + k * 3
                val x = p[i]; val y = p[i + 1] - 0.05f; val z = p[i + 2]
                // About the upright axis, then tipped toward the viewer
                val x1 = x * cy + z * sy
                val z1 = -x * sy + z * cy
                tx[k] = x1
                ty[k] = y * cp - z1 * sp
                tz[k] = y * sp + z1 * cp
            }
            val ax = tx[1] - tx[0]; val ay = ty[1] - ty[0]; val az = tz[1] - tz[0]
            val bx = tx[2] - tx[0]; val by = ty[2] - ty[0]; val bz = tz[2] - tz[0]
            val fx = ay * bz - az * by; val fy = az * bx - ax * bz; val fz = ax * by - ay * bx
            val mx = (tx[0] + tx[1] + tx[2]) / 3; val my = (ty[0] + ty[1] + ty[2]) / 3; val mz = (tz[0] + tz[1] + tz[2]) / 3
            // Facing the camera at (0, 0, camera)?
            visible[t] = fx * -mx + fy * -my + fz * (camera - mz) > 0
            if (!visible[t]) continue
            depth[t] = camera - mz
            for (k in 0 until 3) {
                val f = scale / (camera - tz[k])
                projected[t * 6 + k * 2] = ox + tx[k] * f
                projected[t * 6 + k * 2 + 1] = oy - ty[k] * f
                // The corner's normal, turned the same way
                val i = t * 9 + k * 3
                val nx0 = nn[i]; val ny0 = nn[i + 1]; val nz0 = nn[i + 2]
                val nx = nx0 * cy + nz0 * sy
                val nz1 = -nx0 * sy + nz0 * cy
                val ny = ny0 * cp - nz1 * sp
                val nz = ny0 * sp + nz1 * cp
                val diffuse = max(0f, nx * lx + ny * ly + nz * lz)
                val light = 0.34f + 0.66f * diffuse
                // A touch of rim light so the black fur keeps its shape, and a soft sheen on top
                val rim = (1f - abs(nz)).let { it * it } * 0.2f
                val hx = lx; val hy = ly; val hz = lz + 1f
                val hl = sqrt(hx * hx + hy * hy + hz * hz)
                val spec = max(0f, (nx * hx + ny * hy + nz * hz) / hl).pow(24) * 0.35f
                shaded[t * 3 + k] = shade(mesh.colors[t * 3 + k], light, rim + spec)
            }
        }

        var m = 0
        for (t in 0 until n) if (visible[t]) order[m++] = t
        java.util.Arrays.sort(order, 0, m) { a, b -> depth[b].compareTo(depth[a]) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            for (j in 0 until m) {
                val t = order[j]
                System.arraycopy(projected, t * 6, outVerts, j * 6, 6)
                System.arraycopy(shaded, t * 3, outColors, j * 3, 3)
            }
            canvas.drawVertices(
                AndroidCanvas.VertexMode.TRIANGLES, m * 6, outVerts, 0, null, 0, outColors, 0, null, 0, 0, paint
            )
        } else {
            // drawVertices isn't hardware-accelerated before Android 10: one path a triangle, its corners' average
            for (j in 0 until m) {
                val t = order[j]
                val b = t * 6
                path.reset()
                path.moveTo(projected[b], projected[b + 1])
                path.lineTo(projected[b + 2], projected[b + 3])
                path.lineTo(projected[b + 4], projected[b + 5])
                path.close()
                paint.color = average(shaded[t * 3], shaded[t * 3 + 1], shaded[t * 3 + 2])
                canvas.drawPath(path, paint)
            }
        }
        drawWhiskers(canvas, cy, sy, cp, sp, camera, scale, ox, oy)
    }

    /** On top, fading as his face turns away; hidden once it faces the back. */
    private fun drawWhiskers(
        canvas: AndroidCanvas, cy: Float, sy: Float, cp: Float, sp: Float,
        camera: Float, scale: Float, ox: Float, oy: Float
    ) {
        if (cy <= 0.05f) return
        whiskerPaint.color = Color.White.copy(alpha = (cy * 0.85f).coerceIn(0f, 0.85f)).toArgb()
        whiskerPaint.strokeWidth = scale / camera * 0.012f
        val w = whiskers
        val sxy = FloatArray(4)
        var i = 0
        while (i < w.size) {
            for (e in 0..1) {
                val x = w[i + e * 3]; val y = w[i + e * 3 + 1] - 0.05f; val z = w[i + e * 3 + 2]
                val x1 = x * cy + z * sy
                val z1 = -x * sy + z * cy
                val y2 = y * cp - z1 * sp
                val z2 = y * sp + z1 * cp
                val f = scale / (camera - z2)
                sxy[e * 2] = ox + x1 * f
                sxy[e * 2 + 1] = oy - y2 * f
            }
            canvas.drawLine(sxy[0], sxy[1], sxy[2], sxy[3], whiskerPaint)
            i += 6
        }
    }

    private fun average(a: Int, b: Int, c: Int): Int {
        fun ch(s: Int) = (((a shr s) and 0xFF) + ((b shr s) and 0xFF) + ((c shr s) and 0xFF)) / 3
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun shade(argb: Int, light: Float, add: Float): Int {
        fun ch(c: Int) = (c * light + 255 * add).toInt().coerceIn(0, 255)
        val r = ch((argb shr 16) and 0xFF)
        val g = ch((argb shr 8) and 0xFF)
        val b = ch(argb and 0xFF)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
