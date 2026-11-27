package com.hospitalar.android.ar

import org.junit.Assert.*
import org.junit.Test

class TrackingStabilityTest {
    @Test fun intermittentWorldTrackingDoesNotAlternateRenderModesEveryFrame() {
        val recovery=TrackingRecovery()
        assertTrue(recovery.preferMarker(false,true,1000))
        assertTrue(recovery.preferMarker(true,true,1100))
        assertTrue(recovery.preferMarker(false,true,1200))
        assertTrue(recovery.preferMarker(true,true,2600))
        assertFalse(recovery.preferMarker(true,true,2800))
        assertFalse(recovery.preferMarker(true,false,2900))
    }
    @Test fun shortDecoderGapsDoNotToggleTheCard() {
        val presence=MarkerPresence()
        assertFalse(presence.visible(0))
        presence.observe(1000)
        // The previous 650ms gate hid the card here, despite ordinary intermittent decoder misses.
        assertTrue(presence.visible(1800))
        assertTrue(presence.visible(2500))
        presence.observe(2500)
        assertTrue(presence.visible(4000))
        assertFalse(presence.visible(4301))
    }
    @Test fun resetAndOldResultsCannotRestoreAnotherBed() {
        val presence=MarkerPresence()
        presence.observe(2000); presence.observe(1000)
        assertTrue(presence.visible(3500))
        presence.clear()
        assertFalse(presence.visible(3500))
    }
    @Test fun quaternionSignChangesDoNotCauseRotationFlips() {
        val from=floatArrayOf(0f,0f,0f,1f)
        val sameRotation=floatArrayOf(0f,0f,0f,-1f)
        assertArrayEquals(from,PoseBlend.rotation(from,sameRotation,0.5f),0.00001f)
    }
    @Test fun smoothingConvergesAtDifferentFrameRates() {
        val target=floatArrayOf(1f,0f,0f)
        fun advance(fps: Int): Float {
            var position=floatArrayOf(0f,0f,0f)
            repeat(fps) { position=PoseBlend.translation(position,target,PoseBlend.alpha(1f/fps)) }
            return position[0]
        }
        assertEquals(advance(30),advance(60),0.0001f)
        assertTrue(advance(30)>0.999f)
    }
}
