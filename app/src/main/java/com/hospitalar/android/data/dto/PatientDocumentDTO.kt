package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Metadatos de un archivo del paciente; el contenido se descarga aparte. */
data class PatientDocumentDTO(val id: String, val fileName: String, val mediaType: String, val sizeBytes: Long,
    val category: String, val description: String, val createdAt: String) {
    companion object {
        fun desdeJson(json: JSONObject) = PatientDocumentDTO(json.getString("id"), json.getString("fileName"),
            json.getString("mediaType"), json.getLong("sizeBytes"), json.getString("category"),
            json.optString("description"), json.getString("createdAt"))
    }
}
