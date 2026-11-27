package com.hospitalar.android.ar

import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.TimeUnit

/** Bundled model: ready without a model download. Called only from the decoder worker. */
class CameraQrReader : AutoCloseable {
    private val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())

    fun decode(luminance: ByteArray, width: Int, height: Int): QrRead? {
        // Prefer one wide-baseline corner detector for tracking; alternating estimators changes scale and tilt.
        val zxing by lazy { QrDecoder.decode(luminance,width,height) }
        val nv21 = ByteArray(width*height*3/2) { 128.toByte() }
        luminance.copyInto(nv21)
        // Rotation 0 deliberately preserves the physical CPU-image coordinates used by the intrinsics.
        val image = InputImage.fromByteArray(nv21,width,height,0,InputImage.IMAGE_FORMAT_NV21)
        val found = try { Tasks.await(scanner.process(image),4,TimeUnit.SECONDS) }
            catch(e: Exception) { if(zxing!=null) return zxing else throw e }
        val barcode = found.firstOrNull { it.rawValue?.matches(Regex("hospitalar://bed/[A-Za-z0-9_-]{1,128}")) == true }
            ?: found.firstOrNull { it.rawValue != null } ?: return zxing
        val text = barcode.rawValue ?: return null
        val points = barcode.cornerPoints?.map { Point2(it.x.toDouble(),it.y.toDouble()) }.orEmpty()
        if(points.size!=4) return zxing ?: QrRead(text,points)
        val reference=try { if(text.startsWith("hospitalar://bed/")) QrDecoder.cornerReference(text) else emptyList() }
            catch(_: Exception) { emptyList() }
        return QrRead(text,points,reference)
    }
    override fun close() { scanner.close() }
}
