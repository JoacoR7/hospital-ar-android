package com.hospitalar.android.ar

import kotlin.math.exp
import kotlin.math.sqrt

/** Decoder misses should not toggle the card on every frame. All times use elapsedRealtime. */
class MarkerPresence(private val graceMillis: Long = 1800) {
    private var lastSeen: Long? = null
    fun observe(capturedAt: Long) { lastSeen = maxOf(lastSeen ?: capturedAt,capturedAt) }
    fun visible(now: Long): Boolean = lastSeen?.let { now-it in 0..graceMillis } ?: false
    fun clear() { lastSeen=null }
}

class TrackingRecovery(private val stableMillis: Long=1500) {
    private var lastLoss: Long? = null
    fun preferMarker(worldTracked: Boolean,markerAvailable: Boolean,now: Long): Boolean {
        if(!worldTracked) lastLoss=now
        return markerAvailable && (!worldTracked || lastLoss?.let { now-it<stableMillis }==true)
    }
    fun clear() { lastLoss=null }
}

object PoseBlend {
    fun alpha(deltaSeconds: Float): Float = (1.0-exp(-deltaSeconds.coerceIn(0f,0.1f)/0.09)).toFloat()
    fun translation(from: FloatArray,to: FloatArray,alpha: Float): FloatArray =
        FloatArray(3) { from[it]+(to[it]-from[it])*alpha.coerceIn(0f,1f) }
    fun rotation(from: FloatArray,to: FloatArray,alpha: Float): FloatArray {
        val sign=if(from.indices.sumOf { (from[it]*to[it]).toDouble() }<0) -1f else 1f
        val t=alpha.coerceIn(0f,1f)
        val mixed=FloatArray(4) { from[it]*(1-t)+to[it]*sign*t }
        val length=sqrt(mixed.sumOf { (it*it).toDouble() }).toFloat()
        return if(length>1e-6f) FloatArray(4) { mixed[it]/length } else from.copyOf()
    }
}
