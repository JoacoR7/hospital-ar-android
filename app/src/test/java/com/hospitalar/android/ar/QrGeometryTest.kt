package com.hospitalar.android.ar

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class QrGeometryTest {
    private val reference=listOf(Point2(0.2,0.8),Point2(0.2,0.2),Point2(0.8,0.2),Point2(0.7,0.7))
    @Test fun recoversPhysicalScaleAndTiltFromCameraIntrinsics() {
        val angle=0.45
        val right=doubleArrayOf(cos(angle),0.0,sin(angle))
        val up=doubleArrayOf(0.0,1.0,0.0)
        val position=doubleArrayOf(0.06,-0.02,0.65)
        val pixels=reference.map { p ->
            val camera=DoubleArray(3) { position[it]+right[it]*(p.x-0.5)*0.1+up[it]*(0.5-p.y)*0.1 }
            Point2(800*camera[0]/camera[2]+640,360-810*camera[1]/camera[2])
        }
        val pose=QrGeometry.estimate(reference,pixels,800.0,810.0,640.0,360.0,0.1)!!
        assertEquals(0.06,pose[12].toDouble(),1e-5)
        assertEquals(-0.02,pose[13].toDouble(),1e-5)
        assertEquals(-0.65,pose[14].toDouble(),1e-5)
        assertEquals(cos(angle),pose[0].toDouble(),1e-5)
        assertEquals(-sin(angle),pose[2].toDouble(),1e-5)
        assertEquals(1.0,pose[5].toDouble(),1e-5)
    }
    @Test fun rejectsDegeneratePointsAndUncalibratedFrames() {
        assertNull(QrGeometry.estimate(reference,List(4){Point2(3.0,3.0)},800.0,800.0,640.0,360.0,0.1))
        assertNull(QrGeometry.estimate(reference,reference,0.0,800.0,0.0,0.0,0.1))
        assertNull(QrGeometry.estimate(reference.take(3),reference,800.0,800.0,0.0,0.0,0.1))
    }
    @Test fun readsBackendQrWithFourReferencePatterns() {
        for(text in listOf("hospitalar://bed/demo-bed-22","hospitalar://bed/0123456789abcdefghijklmnopqrstuvwxyzABCDEFG")) {
            val points=QrDecoder.reference(text)
            assertEquals("Backend QR must include the alignment pattern",4,points.size)
            assertTrue(points.all { it.x in 0.0..1.0 && it.y in 0.0..1.0 })
        }
    }
    @Test fun derivesScaleFromActualQrVersionIncludingWhiteMargin() {
        for(text in listOf("hospitalar://bed/demo-bed-22","hospitalar://bed/0123456789abcdefghijklmnopqrstuvwxyzABCDEFG")) {
            val refs=QrDecoder.reference(text)
            val pixels=refs.map { Point2(640+(it.x-0.5)*160,360+(it.y-0.5)*160) }
            val pose=QrGeometry.estimate(refs,pixels,800.0,800.0,640.0,360.0,0.1)!!
            assertEquals(-0.5,pose[14].toDouble(),1e-5)
        }
    }
}
