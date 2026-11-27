package com.hospitalar.android.ar

import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.math.*

data class Point2(val x: Double, val y: Double)
data class QrRead(val text: String, val points: List<Point2>, val reference: List<Point2>? = null)

object QrDecoder {
    fun decode(bytes: ByteArray, width: Int, height: Int): QrRead? = try {
        val source = PlanarYUVLuminanceSource(bytes, width, height, 0, 0, width, height, false)
        val result = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)),
            mapOf(DecodeHintType.TRY_HARDER to true))
        QrRead(result.text, result.resultPoints.map { Point2(it.x.toDouble(), it.y.toDouble()) })
    } catch (_: ReaderException) { null }

    fun reference(text: String): List<Point2> {
        // Same writer, default error correction and 320px quiet zone as QrImageService in Spring Boot.
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 320, 320)
        val pixels = ByteArray(320 * 320) { i -> if (matrix[i % 320, i / 320]) 0 else 255.toByte() }
        return decode(pixels, 320, 320)?.points?.map { Point2(it.x / 320.0, it.y / 320.0) }.orEmpty()
    }

    fun cornerReference(text: String): List<Point2> {
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 320, 320)
        val rect = matrix.enclosingRectangle ?: return emptyList()
        val left = rect[0] / 320.0; val top = rect[1] / 320.0
        val right = (rect[0]+rect[2]) / 320.0; val bottom = (rect[1]+rect[3]) / 320.0
        return listOf(Point2(left,top),Point2(right,top),Point2(right,bottom),Point2(left,bottom))
    }
}

/** Pure calibrated planar pose solver. Returns a column-major QR -> physical OpenGL camera matrix. */
object QrGeometry {
    fun estimate(reference: List<Point2>, image: List<Point2>, fx: Double, fy: Double,
        cx: Double, cy: Double, sizeMeters: Double): FloatArray? {
        if (reference.size != 4 || image.size != 4 || fx <= 0 || fy <= 0 ||
            !sizeMeters.isFinite() || sizeMeters !in 0.02..1.0) return null
        val normalized = image.map { Point2((it.x - cx) / fx, (cy - it.y) / fy) }
        val equations = Array(8) { DoubleArray(9) }
        for (i in 0..3) {
            val x = reference[i].x - 0.5
            val y = 0.5 - reference[i].y
            val (u, v) = normalized[i]
            if (!listOf(x, y, u, v).all(Double::isFinite)) return null
            equations[2*i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u*x, -u*y, u)
            equations[2*i+1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v*x, -v*y, v)
        }
        if (!solve(equations)) return null
        val a = doubleArrayOf(equations[0][8], equations[3][8], equations[6][8])
        val b = doubleArrayOf(equations[1][8], equations[4][8], equations[7][8])
        val na = norm(a); val nb = norm(b)
        if (na < 1e-6 || nb < 1e-6 || na / nb !in 0.6..1.67) return null
        val right = a.map { it / na }.toDoubleArray()
        var up = b.map { it / nb }.toDoubleArray()
        val dot = dot(right, up)
        if (abs(dot) > 0.4) return null
        up = DoubleArray(3) { up[it] - dot * right[it] }.let { v -> val n = norm(v); v.map { it / n }.toDoubleArray() }
        val position = doubleArrayOf(equations[2][8], equations[5][8], 1.0)
            .map { it * 2.0 * sizeMeters / (na + nb) }.toDoubleArray()
        if (position[2] < 0.05 || norm(position) > 8.0 || !position.all(Double::isFinite)) return null
        var error = 0.0
        for (i in 0..3) {
            val p = DoubleArray(3) { position[it] + right[it] * (reference[i].x - 0.5) * sizeMeters +
                up[it] * (0.5 - reference[i].y) * sizeMeters }
            if (p[2] <= 0) return null
            error += (p[0]/p[2]-normalized[i].x).pow(2) + (p[1]/p[2]-normalized[i].y).pow(2)
        }
        if (error > 4 * 0.015.pow(2)) return null
        // CPU image uses physical camera pose: +X right, +Y up, -Z forward in ARCore.
        right[2] = -right[2]; up[2] = -up[2]; position[2] = -position[2]
        val normal = cross(right, up)
        if (dot(normal, position) >= -0.01) return null // reject the back side / mirrored result
        return floatArrayOf(right[0].toFloat(), right[1].toFloat(), right[2].toFloat(), 0f,
            up[0].toFloat(), up[1].toFloat(), up[2].toFloat(), 0f,
            normal[0].toFloat(), normal[1].toFloat(), normal[2].toFloat(), 0f,
            position[0].toFloat(), position[1].toFloat(), position[2].toFloat(), 1f)
    }
    private fun norm(v: DoubleArray) = sqrt(dot(v, v))
    private fun dot(a: DoubleArray, b: DoubleArray) = a.indices.sumOf { a[it] * b[it] }
    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1]*b[2]-a[2]*b[1],
        a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0])
    private fun solve(m: Array<DoubleArray>): Boolean {
        for (c in 0..7) {
            val pivot = (c..7).maxBy { abs(m[it][c]) }
            if (abs(m[pivot][c]) < 1e-10) return false
            val tmp = m[c]; m[c] = m[pivot]; m[pivot] = tmp
            val divisor = m[c][c]
            for (j in c..8) m[c][j] /= divisor
            for (r in 0..7) if (r != c) {
                val f = m[r][c]
                for (j in c..8) m[r][j] -= f * m[c][j]
            }
        }
        return true
    }
}
