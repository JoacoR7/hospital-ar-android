package com.hospitalar.android.ar

import kotlin.math.hypot

/** Choose equivalent square axes whose +Y points up on the actual phone display. */
object CardOrientation {
    fun upright(model: FloatArray,projection: FloatArray): FloatArray {
        val center=project(model[12],model[13],model[14],projection)
        var best=model.copyOf(); var bestScore=Float.NEGATIVE_INFINITY
        repeat(4) { turn ->
            val candidate=model.copyOf()
            for(axis in 0..2) {
                val right=model[axis]; val up=model[4+axis]
                candidate[axis]=when(turn) { 1 -> up; 2 -> -right; 3 -> -up; else -> right }
                candidate[4+axis]=when(turn) { 1 -> -right; 2 -> -up; 3 -> right; else -> up }
            }
            val tip=project(candidate[12]+candidate[4]*0.03f,candidate[13]+candidate[5]*0.03f,
                candidate[14]+candidate[6]*0.03f,projection)
            val dx=tip.first-center.first; val dy=tip.second-center.second
            val length=hypot(dx,dy)
            val score=if(length>1e-6f) dy/length else Float.NEGATIVE_INFINITY
            if(score>bestScore) { best=candidate; bestScore=score }
        }
        return best
    }
    private fun project(x: Float,y: Float,z: Float,p: FloatArray): Pair<Float,Float> {
        val w=p[3]*x+p[7]*y+p[11]*z+p[15]
        return Pair((p[0]*x+p[4]*y+p[8]*z+p[12])/w,(p[1]*x+p[5]*y+p[9]*z+p[13])/w)
    }
}
