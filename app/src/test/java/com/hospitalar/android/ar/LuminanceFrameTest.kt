package com.hospitalar.android.ar

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

class LuminanceFrameTest {
    @Test fun stripsRowPaddingAndHonorsBufferPosition() {
        val buffer=ByteBuffer.allocate(31)
        buffer.position(3)
        val expected=ByteArray(20) { (it+10).toByte() }
        for(y in 0..3) for(x in 0..4) buffer.put(3+y*7+x,expected[y*5+x])
        assertArrayEquals(expected,LuminanceFrame.copy(buffer,5,4,7,1))
        assertEquals(3,buffer.position())
    }
    @Test fun stripsInterleavedPixelsWithoutReadingPastTheLastRow() {
        val buffer=ByteBuffer.allocate(17)
        for(y in 0..2) for(x in 0..2) buffer.put(y*6+x*2,(y*3+x).toByte())
        assertArrayEquals(ByteArray(9){it.toByte()},LuminanceFrame.copy(buffer,3,3,6,2))
    }
    @Test fun decodesBackendQrAcrossRotationsInPaddedCameraFrames() {
        val text="hospitalar://bed/demo-bed-22"
        val qr=QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,240,240)
        val width=640; val height=480; val stride=672
        for(rotation in 0..3) {
            val buffer=ByteBuffer.allocate(stride*height).apply { for(i in 0 until capacity()) put(i,235.toByte()) }
            for(y in 0 until 240) for(x in 0 until 240) {
                val rx=when(rotation) { 1 -> 239-y; 2 -> 239-x; 3 -> y; else -> x }
                val ry=when(rotation) { 1 -> x; 2 -> 239-y; 3 -> 239-x; else -> y }
                buffer.put((ry+120)*stride+rx+200,if(qr[x,y]) 25.toByte() else 235.toByte())
            }
            val read=QrDecoder.decode(LuminanceFrame.copy(buffer,width,height,stride,1),width,height)
            assertNotNull("Rotation $rotation must be readable",read)
            assertEquals(text,read!!.text)
            // Returned points must stay in the original camera frame, independent of rotation.
            assertTrue(read.points.all { it.x in 200.0..440.0 && it.y in 120.0..360.0 })
        }
    }
    @Test fun cornerReferencesPreservePhysicalSizeIncludingWhiteBorder() {
        for(text in listOf("hospitalar://bed/demo-bed-22","hospitalar://bed/0123456789abcdefghijklmnopqrstuvwxyzABCDEFG")) {
            val reference=QrDecoder.cornerReference(text)
            val pixels=reference.map { Point2(640+(it.x-0.5)*160,360+(it.y-0.5)*160) }
            val pose=QrGeometry.estimate(reference,pixels,800.0,800.0,640.0,360.0,0.1)!!
            assertEquals(-0.5,pose[14].toDouble(),1e-5)
        }
    }
}
