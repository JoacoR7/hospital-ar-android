package com.hospitalar.android.ar

import org.junit.Assert.*
import org.junit.Test

class CardOrientationTest {
    private fun marker()=floatArrayOf(1f,0f,0f,0f, 0f,1f,0f,0f, 0f,0f,1f,0f, 0f,0f,-0.5f,1f)
    private fun project(p: FloatArray,x: Float,y: Float,z: Float): Pair<Float,Float> {
        val w=p[3]*x+p[7]*y+p[11]*z+p[15]
        return Pair((p[0]*x+p[4]*y+p[8]*z)/w,(p[1]*x+p[5]*y+p[9]*z)/w)
    }
    @Test fun portraitCpuImageRotationKeepsTheCardAboveTheQrAndTheTextUpright() {
        val projection=CameraProjection.matrix(640,480,500f,500f,320f,240f,floatArrayOf(1f,1f,1f,-1f,-1f,1f))
        val m=CardOrientation.upright(marker(),projection)
        val center=project(projection,m[12],m[13],m[14])
        val top=project(projection,m[12]+m[4]*0.15f,m[13]+m[5]*0.15f,m[14]+m[6]*0.15f)
        val right=project(projection,m[12]+m[0]*0.1f,m[13]+m[1]*0.1f,m[14]+m[2]*0.1f)
        assertTrue("Card must extend above QR on portrait display",top.second>center.second)
        assertEquals(center.first,top.first,0.00001f)
        assertTrue("Text right axis must point right on screen",right.first>center.first)
        assertEquals(center.second,right.second,0.00001f)
        assertArrayEquals(floatArrayOf(0f,0f,-0.5f),floatArrayOf(m[12],m[13],m[14]),0.00001f)
    }
    @Test fun landscapeAlreadyUprightGeometryIsPreserved() {
        val projection=CameraProjection.matrix(640,480,500f,500f,320f,240f,floatArrayOf(-1f,1f,1f,1f,-1f,-1f))
        assertArrayEquals(marker(),CardOrientation.upright(marker(),projection),0.00001f)
    }
}
