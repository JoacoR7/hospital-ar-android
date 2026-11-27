package com.hospitalar.android.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI

class HospitalApi(private val base: String) {
    fun scan(qr: String, token: String?): ClinicalRecord {
        val uri = URI(qr)
        require(uri.scheme == "hospitalar" && uri.host == "bed" &&
            uri.path.matches(Regex("/[A-Za-z0-9_-]{1,128}")) && uri.query == null && uri.fragment == null) {
            "El QR no pertenece a Hospital AR."
        }
        val connection = URI("$base/qr-scans").toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
            connection.doOutput = true
            connection.outputStream.use { it.write(JSONObject().put("qrPublicId", qr).toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) error(when (code) {
                401 -> "Iniciá sesión para consultar esta cama."
                403 -> "Tu usuario no tiene permiso para ver esta información."
                404 -> "QR inexistente o revocado."
                429 -> "Demasiadas consultas. Esperá unos segundos."
                else -> "No se pudo consultar la cama (HTTP $code)."
            })
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return ClinicalRecord.parse(JSONObject(body))
        } finally { connection.disconnect() }
    }
}
