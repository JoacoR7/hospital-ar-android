package com.hospitalar.android.ar

/** Physical CPU camera -> display clip space, independent of ARCore world tracking. */
object CameraProjection {
    fun matrix(width: Int,height: Int,fx: Float,fy: Float,cx: Float,cy: Float,
        ndcBasis: FloatArray,near: Float=0.03f,far: Float=20f): FloatArray {
        require(width>0 && height>0 && ndcBasis.size==6 && fx>0 && fy>0)
        val ax=ndcBasis[2]-ndcBasis[0]; val bx=ndcBasis[4]-ndcBasis[0]; val tx=ndcBasis[0]
        val ay=ndcBasis[3]-ndcBasis[1]; val by=ndcBasis[5]-ndcBasis[1]; val ty=ndcBasis[1]
        return floatArrayOf(ax*fx/width,ay*fx/width,0f,0f,
            -bx*fy/height,-by*fy/height,0f,0f,
            -(ax*cx/width+bx*cy/height+tx),-(ay*cx/width+by*cy/height+ty),-(far+near)/(far-near),-1f,
            0f,0f,-2f*far*near/(far-near),0f)
    }
}
