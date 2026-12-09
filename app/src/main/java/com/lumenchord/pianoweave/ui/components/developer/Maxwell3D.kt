package com.lumenchord.pianoweave.ui.components.developer

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Maxwell as a real 3D model, built here from ellipsoids and cones (no model file, no 3D library): a chubby black
 * cat, white muzzle, chest, belly and paws, green-gold eyes, pink nose and inner ears, a curled tail. [angleDegrees]
 * turns him about his upright axis; he is seen from a little above, lit from the upper left, flat-shaded.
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
        drawIntoCanvas { canvas ->
            renderer.draw(canvas.nativeCanvas, size.width, size.height, angleDegrees)
        }
    }
}

/** Triangles, unrolled: 9 floats each (three x, y, z), and one base colour each. */
private class Mesh(val positions: FloatArray, val colors: IntArray) {
    val triangles get() = colors.size
}

private class MeshBuilder {
    private val positions = ArrayList<Float>()
    private val colors = ArrayList<Int>()

    /** One triangle, wound so its normal points away from [inside]. */
    private fun triangle(a: FloatArray, b: FloatArray, c: FloatArray, inside: FloatArray, color: Int) {
        val n = cross(sub(b, a), sub(c, a))
        val centroid = floatArrayOf((a[0] + b[0] + c[0]) / 3, (a[1] + b[1] + c[1]) / 3, (a[2] + b[2] + c[2]) / 3)
        val outward = dot(n, sub(centroid, inside)) >= 0
        val (p, q) = if (outward) b to c else c to b
        for (v in listOf(a, p, q)) v.forEach { positions.add(it) }
        colors.add(color)
    }

    /** An ellipsoid; [colorAt] picks each triangle's colour from its centroid, for patches like the white chest. */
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
        for (ring in 0 until rings) for (seg in 0 until segments) {
            val a = point(ring, seg)
            val b = point(ring + 1, seg)
            val c = point(ring + 1, seg + 1)
            val d = point(ring, seg + 1)
            if (ring != 0) triangle(a, b, d, center, colorOf(colorAt, a, b, d))
            if (ring != rings - 1) triangle(b, c, d, center, colorOf(colorAt, b, c, d))
        }
    }

    /** A cone from a round base to [apex], capped. */
    fun cone(base: FloatArray, apex: FloatArray, radius: Float, segments: Int, color: Int) {
        val axis = normalize(sub(apex, base))
        // Two directions across the axis
        val helper = if (kotlin.math.abs(axis[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
        val u = normalize(cross(axis, helper))
        val v = cross(axis, u)
        val inside = floatArrayOf((base[0] + apex[0]) / 2, (base[1] + apex[1]) / 2, (base[2] + apex[2]) / 2)
        fun rim(i: Int): FloatArray {
            val a = 2 * PI * i / segments
            val cu = (cos(a) * radius).toFloat()
            val sv = (sin(a) * radius).toFloat()
            return floatArrayOf(base[0] + u[0] * cu + v[0] * sv, base[1] + u[1] * cu + v[1] * sv, base[2] + u[2] * cu + v[2] * sv)
        }
        for (i in 0 until segments) {
            triangle(rim(i), rim(i + 1), apex, inside, color)
            triangle(rim(i + 1), rim(i), base, inside, color)
        }
    }

    private fun colorOf(colorAt: (Float, Float, Float) -> Int, a: FloatArray, b: FloatArray, c: FloatArray) =
        colorAt((a[0] + b[0] + c[0]) / 3, (a[1] + b[1] + c[1]) / 3, (a[2] + b[2] + c[2]) / 3)

    fun build() = Mesh(positions.toFloatArray(), colors.toIntArray())
}

private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
private fun cross(a: FloatArray, b: FloatArray) =
    floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
private fun normalize(a: FloatArray): FloatArray {
    val l = sqrt(dot(a, a)).coerceAtLeast(1e-6f)
    return floatArrayOf(a[0] / l, a[1] / l, a[2] / l)
}

private val FUR = Color(0xFF1A1A1C).toArgb()
private val WHITE = Color(0xFFF2F0EA).toArgb()
private val PINK = Color(0xFFE48D9C).toArgb()
private val EYE = Color(0xFFB9C93A).toArgb()
private val PUPIL = Color(0xFF050505).toArgb()

/**
 * The model, in units about his body's half-width: y up, z out of his face (toward the viewer at angle 0),
 * standing on four short legs at y ≈ -0.6.
 */
private val maxwellMesh: Mesh by lazy {
    MeshBuilder().apply {
        // Body: a fat loaf, white underneath and on the chest
        ellipsoid(0f, 0f, 0f, 0.58f, 0.46f, 0.82f, 18, 12) { _, y, z ->
            if (y < -0.28f || (z > 0.45f && y < 0.12f)) WHITE else FUR
        }
        // Legs, white paws
        for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) {
            ellipsoid(sx * 0.32f, -0.42f, sz * 0.48f, 0.14f, 0.2f, 0.14f, 10, 6) { _, y, _ ->
                if (y < -0.47f) WHITE else FUR
            }
        }
        // Tail: up from the back in a curl
        for (i in 0..9) {
            val a = PI * 0.15 + PI * 0.75 * i / 9 // a quarter-and-more circle behind him
            val ty = (0.36 - 0.3 * cos(a)).toFloat()
            val tz = (-0.8 - 0.26 * sin(a)).toFloat()
            ellipsoid(0f, ty, tz, 0.085f, 0.085f, 0.085f, 8, 5) { _, _, _ -> FUR }
        }
        // Head, white chin
        ellipsoid(0f, 0.36f, 0.74f, 0.44f, 0.38f, 0.36f, 18, 12) { _, y, z ->
            if (y < 0.2f && z > 0.9f) WHITE else FUR
        }
        // Muzzle, nose
        ellipsoid(0f, 0.22f, 1.04f, 0.22f, 0.14f, 0.11f, 12, 8) { _, _, _ -> WHITE }
        ellipsoid(0f, 0.3f, 1.14f, 0.055f, 0.038f, 0.03f, 8, 5) { _, _, _ -> PINK }
        // Eyes, with tall pupils
        for (sx in listOf(-1f, 1f)) {
            ellipsoid(sx * 0.17f, 0.44f, 1.05f, 0.085f, 0.07f, 0.045f, 10, 6) { _, _, _ -> EYE }
            ellipsoid(sx * 0.17f, 0.44f, 1.088f, 0.028f, 0.058f, 0.014f, 8, 5) { _, _, _ -> PUPIL }
        }
        // Ears, pink inside
        for (sx in listOf(-1f, 1f)) {
            cone(floatArrayOf(sx * 0.24f, 0.62f, 0.7f), floatArrayOf(sx * 0.32f, 0.94f, 0.68f), 0.14f, 10, FUR)
            cone(floatArrayOf(sx * 0.24f, 0.62f, 0.77f), floatArrayOf(sx * 0.31f, 0.87f, 0.75f), 0.085f, 8, PINK)
        }
    }.build()
}

/** Turns, lights, sorts and draws the mesh; buffers kept between frames. */
private class MaxwellRenderer {
    private val mesh = maxwellMesh
    private val n = mesh.triangles
    private val projected = FloatArray(n * 6)
    private val shaded = IntArray(n)
    private val depth = FloatArray(n)
    private val visible = BooleanArray(n)
    private val order = Array(n) { it }
    private val outVerts = FloatArray(n * 6)
    private val outColors = IntArray(n * 3)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = android.graphics.Path()

    fun draw(canvas: AndroidCanvas, width: Float, height: Float, angleDegrees: Float) {
        val yaw = angleDegrees * PI.toFloat() / 180f
        val pitch = 0.28f // seen from a little above
        val cy = cos(yaw); val sy = sin(yaw)
        val cp = cos(pitch); val sp = sin(pitch)
        val camera = 4.2f
        val scale = minOf(width, height) * 0.4f * camera // a unit at the middle spans 0.4 of the size
        val ox = width / 2; val oy = height * 0.55f
        // Light from the upper left, in front
        val lx = -0.45f; val ly = 0.65f; val lz = 0.62f

        val p = mesh.positions
        val tx = FloatArray(3); val ty = FloatArray(3); val tz = FloatArray(3)
        for (t in 0 until n) {
            for (k in 0 until 3) {
                val i = t * 9 + k * 3
                val x = p[i]; val y = p[i + 1] - 0.15f; val z = p[i + 2]
                // About the upright axis, then tipped toward the viewer
                val x1 = x * cy + z * sy
                val z1 = -x * sy + z * cy
                tx[k] = x1
                ty[k] = y * cp - z1 * sp
                tz[k] = y * sp + z1 * cp
            }
            val ax = tx[1] - tx[0]; val ay = ty[1] - ty[0]; val az = tz[1] - tz[0]
            val bx = tx[2] - tx[0]; val by = ty[2] - ty[0]; val bz = tz[2] - tz[0]
            var nx = ay * bz - az * by; var ny = az * bx - ax * bz; var nz = ax * by - ay * bx
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
            nx /= len; ny /= len; nz /= len
            val mx = (tx[0] + tx[1] + tx[2]) / 3; val my = (ty[0] + ty[1] + ty[2]) / 3; val mz = (tz[0] + tz[1] + tz[2]) / 3
            // Facing the camera at (0, 0, camera)?
            visible[t] = nx * -mx + ny * -my + nz * (camera - mz) > 0
            if (!visible[t]) continue
            depth[t] = camera - mz
            for (k in 0 until 3) {
                val f = scale / (camera - tz[k])
                projected[t * 6 + k * 2] = ox + tx[k] * f
                projected[t * 6 + k * 2 + 1] = oy - ty[k] * f
            }
            val light = 0.38f + 0.62f * max(0f, nx * lx + ny * ly + nz * lz)
            // A touch of rim light so the black fur keeps its shape
            val rim = (1f - kotlin.math.abs(nz)).let { it * it } * 0.18f
            shaded[t] = shade(mesh.colors[t], light, rim)
        }

        var m = 0
        for (t in 0 until n) if (visible[t]) order[m++] = t
        java.util.Arrays.sort(order, 0, m) { a, b -> depth[b].compareTo(depth[a]) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            for (j in 0 until m) {
                val t = order[j]
                System.arraycopy(projected, t * 6, outVerts, j * 6, 6)
                outColors[j * 3] = shaded[t]; outColors[j * 3 + 1] = shaded[t]; outColors[j * 3 + 2] = shaded[t]
            }
            canvas.drawVertices(
                AndroidCanvas.VertexMode.TRIANGLES, m * 6, outVerts, 0, null, 0, outColors, 0, null, 0, 0, paint
            )
        } else {
            // drawVertices isn't hardware-accelerated before Android 10: one path a triangle
            for (j in 0 until m) {
                val t = order[j]
                val b = t * 6
                path.reset()
                path.moveTo(projected[b], projected[b + 1])
                path.lineTo(projected[b + 2], projected[b + 3])
                path.lineTo(projected[b + 4], projected[b + 5])
                path.close()
                paint.color = shaded[t]
                canvas.drawPath(path, paint)
            }
        }
    }

    private fun shade(argb: Int, light: Float, rim: Float): Int {
        fun ch(c: Int) = (c * light + 255 * rim).toInt().coerceIn(0, 255)
        val r = ch((argb shr 16) and 0xFF)
        val g = ch((argb shr 8) and 0xFF)
        val b = ch(argb and 0xFF)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
