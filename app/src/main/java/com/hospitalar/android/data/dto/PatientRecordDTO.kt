package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Respuesta de GET /patients/{id}/clinical-history. */
data class PatientRecordDTO(val patientId: String, val displayName: String, val admissionReason: String,
    val entries: List<ClinicalHistoryEntryDTO>, val documents: List<PatientDocumentDTO>) {
    companion object {
        fun desdeJson(json: JSONObject): PatientRecordDTO {
            val entries = json.optJSONArray("entries")
            val documents = json.optJSONArray("documents")
            return PatientRecordDTO(json.getString("patientId"), json.getString("displayName"), json.optString("admissionReason"),
                if (entries == null) emptyList() else (0 until entries.length()).map { ClinicalHistoryEntryDTO.desdeJson(entries.getJSONObject(it)) },
                if (documents == null) emptyList() else (0 until documents.length()).map { PatientDocumentDTO.desdeJson(documents.getJSONObject(it)) })
        }
    }
}
