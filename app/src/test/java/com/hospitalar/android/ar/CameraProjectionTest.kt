package com.hospitalar.android.ar

import org.junit.Assert.*
import org.junit.Test

class CameraProjectionTest {
    @Test fun projectsCpuCameraCoordinatesIntoLandscapeAndPortraitDisplays() {
        val points=listOf(floatArrayOf(0.04f,-0.02f,-0.6f),floatArrayOf(-0.1f,0.08f,-1.2f))
        val mappings=listOf(floatArrayOf(-1f,1f,1f,1f,-1f,-1f),floatArrayOf(1f,1f,1f,-1f,-1f,1f))
        for(basis in mappings) {
            val matrix=CameraProjection.matrix(640,480,500f,510f,315f,242f,basis)
            for(p in points) {
                val u=(500*p[0]/-p[2]+315)/640; val v=(242-510*p[1]/-p[2])/480
                val expectedX=basis[0]+(basis[2]-basis[0])*u+(basis[4]-basis[0])*v
                val expectedY=basis[1]+(basis[3]-basis[1])*u+(basis[5]-basis[1])*v
                val actualX=(matrix[0]*p[0]+matrix[4]*p[1]+matrix[8]*p[2]+matrix[12])/-p[2]
                val actualY=(matrix[1]*p[0]+matrix[5]*p[1]+matrix[9]*p[2]+matrix[13])/-p[2]
                assertEquals(expectedX,actualX,0.00001f)
                assertEquals(expectedY,actualY,0.00001f)
            }
        }
    }
}
