package com.hospitalar.android.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.view.WindowManager
import android.widget.*
import com.hospitalar.android.BuildConfig
import com.hospitalar.android.service.PatientRecordService
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

class PatientRecordDialog(private val activity: Activity,private val service: PatientRecordService,private val medical: Boolean,
    private val token: ((String?,String?)->Unit)->Unit) {
    private val worker=Executors.newSingleThreadExecutor()
    private val dialog=Dialog(activity)
    private lateinit var body: LinearLayout
    private lateinit var message: TextView
    private var viewer: PatientDocumentViewer?=null
    private var closed=false
    private var request=0
    private lateinit var patientId: String
    fun show(id: String,name: String) {
        patientId=id
        val root=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL; setPadding(26,28,26,22); setBackgroundColor(Color.rgb(9,25,34)) }
        root.addView(text(if(medical) "Historia clínica y archivos" else "Notas de enfermería y archivos",21,true)); root.addView(text(name,17))
        val actions=LinearLayout(activity)
        actions.addView(button("Actualizar") { load() })
        if(medical) actions.addView(button("Historia en PDF") { open("Historia clínica.pdf","application/pdf") { service.historiaPdf(patientId,it) } })
        actions.addView(button("Cerrar") { close() })
        root.addView(actions)
        message=text("",14); root.addView(message)
        body=LinearLayout(activity).apply { orientation=LinearLayout.VERTICAL }
        root.addView(ScrollView(activity).apply { addView(body) },LinearLayout.LayoutParams(-1,0,1f))
        dialog.setContentView(root); dialog.setOnDismissListener { dispose() }; dialog.show(); dialog.window?.setLayout(-1,-1)
        if(!BuildConfig.DEBUG) dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        load()
    }
    private fun load() {
        val current=++request; message.text="Cargando historia clínica…"
        token { access,error ->
            if(closed || current!=request) return@token
            if(error!=null) { message.text=error; return@token }
            worker.execute {
                try {
                    val data=service.historia(patientId,access)
                    activity.runOnUiThread { if(!closed && current==request) {
                        body.removeAllViews(); message.text="Información actual del servidor"
                        body.addView(text("Motivo de internación",18,true)); body.addView(text(data.reason,16))
                        body.addView(text(if(medical) "Entradas de historia clínica" else "Notas de enfermería",18,true))
                        if(data.entries.isEmpty()) body.addView(text(if(medical) "Sin entradas adicionales." else "Sin notas de enfermería.",15))
                        data.entries.forEach { entry ->
                            body.addView(text(entry.title,17,true)); body.addView(text("${date(entry.occurredAt)} · ${entry.author}",13))
                            body.addView(text(entry.body,16))
                        }
                        body.addView(text("Archivos del paciente",18,true))
                        if(data.documents.isEmpty()) body.addView(text("Sin archivos adjuntos.",15))
                        data.documents.forEach { file ->
                            val category=when(file.category) { "CLINICAL_HISTORY" -> "Historia clínica"; "STUDY" -> "Estudio"; else -> "Archivo" }
                            body.addView(text("$category · ${date(file.createdAt)}",13))
                            if(file.description.isNotBlank()) body.addView(text(file.description,15))
                            body.addView(button("Ver ${file.name}") { open(file.name,file.mediaType) { service.documento(patientId,file.id,it) } })
                        }
                    } }
                } catch(e: Exception) { failure(e) }
            }
        }
    }
    private fun open(name: String,type: String,download: (String?)->ByteArray) {
        message.text="Descargando archivo…"
        val current=request
        token { access,error ->
            if(closed) return@token
            if(error!=null) { message.text=error; return@token }
            worker.execute {
                try {
                    val bytes=download(access)
                    activity.runOnUiThread { if(!closed && current==request) {
                        viewer?.close(); viewer=PatientDocumentViewer(activity).also { it.show(bytes,type,name) }
                        message.text="Información actual del servidor"
                    } }
                } catch(e: Exception) { failure(e) }
            }
        }
    }
    private fun failure(e: Exception) { activity.runOnUiThread { if(!closed) message.text=if(e is java.io.IOException)
        "No se pudo conectar al servidor. Revisá la conexión y volvé a intentar." else e.message ?: "No se pudo completar la consulta." } }
    fun close() { if(dialog.isShowing) dialog.dismiss() else dispose() }
    private fun dispose() { if(closed) return; closed=true; request++; viewer?.close(); worker.shutdown() }
    private fun date(raw: String): String=try { DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault()).format(Instant.parse(raw)) } catch(_: Exception) { raw }
    private fun text(value: String,size: Int,bold: Boolean=false)=TextView(activity).apply {
        text=value; textSize=size.toFloat(); setTextColor(if(bold) Color.rgb(72,224,180) else Color.WHITE); setPadding(0,12,0,10); setTextIsSelectable(true)
    }
    private fun button(value: String,action: ()->Unit)=Button(activity).apply { text=value; textSize=12f; isAllCaps=false; setOnClickListener { action() } }
}
