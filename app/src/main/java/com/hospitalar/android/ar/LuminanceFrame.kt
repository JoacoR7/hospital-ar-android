package com.hospitalar.android.ar

import java.nio.ByteBuffer

object LuminanceFrame {
    fun copy(source: ByteBuffer,width: Int,height: Int,rowStride: Int,pixelStride: Int): ByteArray {
        require(width>0 && height>0 && rowStride>0 && pixelStride>0)
        val input=source.duplicate()
        val origin=input.position()
        val output=ByteArray(width*height)
        for(y in 0 until height) {
            val row=origin+y*rowStride
            if(pixelStride==1) {
                input.position(row)
                input.get(output,y*width,width)
            } else for(x in 0 until width) output[y*width+x]=input.get(row+x*pixelStride)
        }
        return output
    }
}
