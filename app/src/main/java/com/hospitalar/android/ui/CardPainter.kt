package com.hospitalar.android.ui

import android.graphics.*
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.hospitalar.android.data.model.ClinicalRecord

object CardPainter {
    private fun layout(text: String, size: Float, width: Int, color: Int = Color.WHITE): StaticLayout =
        StaticLayout.Builder.obtain(text,0,text.length,TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize=size; this.color=color; typeface=Typeface.create("sans-serif",Typeface.NORMAL)
        },width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(8f,1f).build()

    fun pages(record: ClinicalRecord, module: Int): List<String> {
        val text = record.modules[module].body
        val l = layout(text,32f,864)
        val pages = mutableListOf<String>()
        var start = 0
        while (start < l.lineCount) {
            var end = start+1
            while (end < l.lineCount && l.getLineBottom(end)-l.getLineTop(start) <= 340) end++
            pages += text.substring(l.getLineStart(start),l.getLineEnd(end-1)).trim()
            start = end
        }
        return pages.ifEmpty { listOf("Sin datos registrados.") }
    }

    fun draw(record: ClinicalRecord, module: Int, page: Int): Bitmap {
        val bitmap=Bitmap.createBitmap(960,800,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(bitmap)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color=Color.rgb(10,27,38); canvas.drawRoundRect(4f,4f,956f,796f,32f,32f,paint)
        paint.color=Color.rgb(72,224,180); canvas.drawRoundRect(40f,40f,48f,246f,4f,4f,paint)
        fun text(value:String,x:Float,y:Float,size:Float,color:Int=Color.WHITE,bold:Boolean=false) {
            paint.color=color; paint.textSize=size; paint.typeface=Typeface.create("sans-serif",if(bold) Typeface.BOLD else Typeface.NORMAL)
            canvas.drawText(value,x,y,paint)
        }
        val mint=Color.rgb(72,224,180); val gray=Color.rgb(166,190,201)
        text("HOSPITAL AR  /  ${record.bed}",76f,78f,25f,mint,true)
        // Single-line headers are ellipsized to keep all server data inside the texture.
        fun header(value:String,y:Float,size:Float,color:Int,bold:Boolean=false) {
            val tp=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=size }
            val short=android.text.TextUtils.ellipsize(value,tp,820f,android.text.TextUtils.TruncateAt.END).toString()
            text(short,76f,y,size,color,bold)
        }
        header(record.name,136f,43f,Color.WHITE,true)
        header(record.demographics,180f,28f,gray)
        header(record.location,221f,26f,gray)
        paint.color=Color.rgb(39,64,78); canvas.drawLine(48f,265f,912f,265f,paint)
        text(record.modules[module].title,48f,320f,36f,mint,true)
        val pages=pages(record,module); val index=page.coerceIn(pages.indices)
        canvas.save(); canvas.translate(48f,350f)
        layout(pages[index],32f,864).draw(canvas); canvas.restore()
        text("${index+1} / ${pages.size}",48f,753f,23f,gray)
        val updated=record.updated.take(25)
        text("Actualizado: $updated",240f,753f,23f,gray)
        return bitmap
    }
}
