package com.hospitalar.android.ar

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class StablePoseFilterTest {
    private fun pose(x: Float=0f,z: Float=-0.5f,angle: Float=0f): PoseEstimate {
        val half=angle*PI.toFloat()/360
        return PoseEstimate(floatArrayOf(x,0f,z),floatArrayOf(sin(half),0f,0f,cos(half)))
    }
    @Test fun aStationaryCameraDoesNotChaseSubpixelNoise() {
        val filter=StablePoseFilter()
        val origin=filter.update(pose(),0.5f,1000)
        repeat(100) { index ->
            val noisy=pose(if(index%2==0) 0.002f else -0.002f,
                -0.5f+if(index%3==0) 0.001f else -0.001f,
                if(index%2==0) 1f else -1f)
            val stable=filter.update(noisy,0.5f,1100+index*100L)
            assertArrayEquals(origin.translation,stable.translation,0.00001f)
            assertTrue(StablePoseFilter.angle(origin.rotation,stable.rotation)<0.01f)
        }
    }
    @Test fun isolatedBadPosesDoNotThrowThePanelAcrossTheScreen() {
        val filter=StablePoseFilter()
        val initial=filter.update(pose(),0.5f,1000)
        val spike=filter.update(pose(0.3f,-0.8f,65f),0.5f,1100)
        assertArrayEquals(initial.translation,spike.translation,0.00001f)
        assertTrue(StablePoseFilter.angle(initial.rotation,spike.rotation)<0.01f)
        val recovered=filter.update(pose(),0.5f,1200)
        assertArrayEquals(initial.translation,recovered.translation,0.00001f)
    }
    @Test fun confirmedMovementStillMovesThePanel() {
        val filter=StablePoseFilter()
        filter.update(pose(),0.5f,1000)
        assertEquals(0f,filter.update(pose(0.1f),0.5f,1100).translation[0],0.00001f)
        var result=pose()
        repeat(20) { result=filter.update(pose(0.1f),0.5f,1200+it*100L) }
        assertTrue("Confirmed motion must be followed",result.translation[0]>0.096f)
        assertTrue(result.translation[0]<=0.1f)
    }
    @Test fun slowIntentionalMotionDoesNotRemainFrozen() {
        val filter=StablePoseFilter()
        filter.update(pose(),0.5f,1000)
        var result=pose()
        repeat(25) { index -> result=filter.update(pose((index+1)*0.004f),0.5f,1100+index*100L) }
        assertTrue(result.translation[0]>0.075f)
    }
    @Test fun equivalentQuaternionSignsDoNotRotateThePanel() {
        val filter=StablePoseFilter()
        filter.update(pose(),0.5f,1000)
        repeat(20) { index ->
            val q=if(index%2==0) -1f else 1f
            val result=filter.update(PoseEstimate(floatArrayOf(0f,0f,-0.5f),floatArrayOf(0f,0f,0f,q)),0.5f,1100+index*100L)
            assertTrue(abs(result.rotation[3])>0.99999f)
        }
    }
    @Test fun resettingOrReacquiringDoesNotReuseTheOldPose() {
        val filter=StablePoseFilter()
        filter.update(pose(),0.5f,1000)
        assertEquals(0.2f,filter.update(pose(0.2f),0.5f,4000).translation[0],0.00001f)
        filter.clear()
        assertEquals(-0.2f,filter.update(pose(-0.2f),0.5f,4100).translation[0],0.00001f)
    }
}
