package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Entrada de historia clínica de GET /patients/{id}/clinical-history. */
data class ClinicalHistoryEntryDTO(val title: String, val body: String, val occurredAt: String, val authorName: String) {
    companion object {
        fun desdeJson(json: JSONObject) = ClinicalHistoryEntryDTO(json.getString("title"), json.getString("body"),
            json.getString("occurredAt"), json.getString("authorName"))
    }
}
