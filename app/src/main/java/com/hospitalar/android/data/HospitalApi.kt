package com.hospitalar.android.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID

class HospitalApi(private val base: String) {
    fun scan(qr: String, token: String?): ClinicalRecord {
        val uri = URI(qr)
        require(uri.scheme == "hospitalar" && uri.host == "bed" &&
            uri.path.matches(Regex("/[A-Za-z0-9_-]{1,128}")) && uri.query == null && uri.fragment == null) {
            "El QR no pertenece a Hospital AR."
        }
        return ClinicalRecord.parse(JSONObject(String(execute("/qr-scans",token,
            JSONObject().put("qrPublicId",qr).toString(),"QR inexistente o revocado."),Charsets.UTF_8)))
    }
    fun history(patientId: String,token: String?): PatientHistory = PatientHistory.parse(JSONObject(
        String(execute("/patients/${id(patientId)}/clinical-history",token),Charsets.UTF_8)))
    fun document(patientId: String,documentId: String,token: String?): ByteArray =
        execute("/patients/${id(patientId)}/documents/${id(documentId)}/content",token)
    fun historyPdf(patientId: String,token: String?): ByteArray = execute("/patients/${id(patientId)}/clinical-history.pdf",token)
    private fun id(value: String)=UUID.fromString(value).toString()
    private fun execute(path: String,token: String?,body: String?=null,notFound: String="El archivo o paciente ya no está disponible."): ByteArray {
        val connection = URI("$base$path").toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = if(body!=null) "POST" else "GET"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "*/*")
            if (!token.isNullOrBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
            if(body!=null) {
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            if (code !in 200..299) error(when (code) {
                401 -> "Iniciá sesión para consultar esta cama."
                403 -> "Tu usuario no tiene permiso para ver esta información."
                404 -> notFound
                429 -> "Demasiadas consultas. Esperá unos segundos."
                else -> "No se pudo completar la consulta (HTTP $code)."
            })
            val limit=12*1024*1024
            require(connection.contentLengthLong<=limit) { "El archivo es demasiado grande para abrirlo en el celular." }
            return connection.inputStream.use { input ->
                java.io.ByteArrayOutputStream().use { output ->
                    val buffer=ByteArray(8192)
                    var count=input.read(buffer)
                    while(count!=-1) {
                        require(output.size()+count<=limit) { "El archivo es demasiado grande para abrirlo en el celular." }
                        output.write(buffer,0,count); count=input.read(buffer)
                    }
                    output.toByteArray()
                }
            }
        } finally { connection.disconnect() }
    }
}
