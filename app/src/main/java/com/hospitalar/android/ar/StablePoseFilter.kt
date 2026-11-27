package com.hospitalar.android.ar

import kotlin.math.*

data class PoseEstimate(val translation: FloatArray,val rotation: FloatArray)

/** Reject single-frame jumps, median-filter marker noise and hold small changes instead of chasing them. */
class StablePoseFilter {
    private val samples=ArrayDeque<PoseEstimate>()
    private var filtered: PoseEstimate?=null
    private var pendingJump: PoseEstimate?=null
    private var lastAt=0L

    fun clear() { samples.clear(); filtered=null; pendingJump=null; lastAt=0L }

    fun update(sample: PoseEstimate,distanceMeters: Float,at: Long): PoseEstimate {
        require(sample.translation.size==3 && sample.rotation.size==4 &&
            sample.translation.all(Float::isFinite) && sample.rotation.all(Float::isFinite))
        if(lastAt!=0L && at-lastAt>1800) clear()
        val distance=distanceMeters.coerceIn(0.1f,8f)
        val radius=max(0.002f,distance*0.006f)
        val previous=filtered
        val dt=if(lastAt==0L) 0.1f else ((at-lastAt)/1000f).coerceIn(0.016f,0.25f)
        lastAt=at
        if(previous==null) {
            val initial=copy(sample)
            samples.addLast(initial); filtered=initial
            return copy(initial)
        }

        val jumpDistance=max(0.03f,distance*0.08f)
        if(length(previous.translation,sample.translation)>jumpDistance || angle(previous.rotation,sample.rotation)>25f) {
            val pending=pendingJump
            if(pending==null || length(pending.translation,sample.translation)>max(0.015f,distance*0.035f) ||
                angle(pending.rotation,sample.rotation)>8f) {
                pendingJump=copy(sample)
                return copy(previous)
            }
            // A coherent displacement in consecutive captures is movement, rather than one bad estimate.
            samples.clear()
        }
        pendingJump=null
        samples.addLast(copy(sample))
        while(samples.size>5) samples.removeFirst()
        val center=PoseEstimate(FloatArray(3) { axis -> median(samples.map { it.translation[axis] }) },
            normalize(FloatArray(4) { axis -> median(samples.map {
                val sign=if(dot(it.rotation,previous.rotation)<0) -1f else 1f
                it.rotation[axis]*sign
            }) }))
        val displacement=length(previous.translation,center.translation)
        val rotationChange=angle(previous.rotation,center.rotation)
        val position=if(displacement<=radius) previous.translation.copyOf() else {
            val tau=if(displacement>radius*4) 0.07f else 0.32f
            PoseBlend.translation(previous.translation,center.translation,(1-exp(-dt/tau)))
        }
        val rotation=if(rotationChange<=2f) previous.rotation.copyOf() else {
            val tau=if(rotationChange>9f) 0.10f else 0.42f
            PoseBlend.rotation(previous.rotation,center.rotation,(1-exp(-dt/tau)))
        }
        val result=PoseEstimate(position,rotation)
        filtered=result
        return copy(result)
    }

    private fun median(values: List<Float>): Float {
        val sorted=values.sorted(); val middle=sorted.size/2
        return if(sorted.size%2==0) (sorted[middle-1]+sorted[middle])/2 else sorted[middle]
    }
    private fun normalize(value: FloatArray): FloatArray {
        val norm=sqrt(dot(value,value))
        return if(norm>1e-6f) FloatArray(4) { value[it]/norm } else floatArrayOf(0f,0f,0f,1f)
    }
    private fun copy(value: PoseEstimate)=PoseEstimate(value.translation.copyOf(),value.rotation.copyOf())
    companion object {
        private fun dot(a: FloatArray,b: FloatArray)=a.indices.sumOf { (a[it]*b[it]).toDouble() }.toFloat()
        fun length(a: FloatArray,b: FloatArray)=sqrt(a.indices.sumOf { ((a[it]-b[it]).toDouble()).pow(2) }).toFloat()
        fun angle(a: FloatArray,b: FloatArray): Float =
            (2*acos((abs(dot(a,b))/sqrt(dot(a,a)*dot(b,b))).coerceIn(0f,1f))*180/PI).toFloat()
    }
}
