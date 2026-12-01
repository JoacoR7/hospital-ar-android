package com.hospitalar.android.data

import org.json.JSONObject

data class PatientDocument(val id: String,val name: String,val mediaType: String,val sizeBytes: Long,
    val category: String,val description: String,val createdAt: String)
data class HistoryEntry(val title: String,val body: String,val occurredAt: String,val author: String)
data class PatientHistory(val patientId: String,val name: String,val reason: String,
    val entries: List<HistoryEntry>,val documents: List<PatientDocument>) {
    companion object {
        fun parse(json: JSONObject): PatientHistory {
            val entries=json.optJSONArray("entries")
            val documents=json.optJSONArray("documents")
            return PatientHistory(json.getString("patientId"),json.getString("displayName"),json.optString("admissionReason"),
                if(entries==null) emptyList() else (0 until entries.length()).map { index ->
                    val e=entries.getJSONObject(index)
                    HistoryEntry(e.getString("title"),e.getString("body"),e.getString("occurredAt"),e.getString("authorName"))
                },if(documents==null) emptyList() else (0 until documents.length()).map { index ->
                    val d=documents.getJSONObject(index)
                    PatientDocument(d.getString("id"),d.getString("fileName"),d.getString("mediaType"),d.getLong("sizeBytes"),
                        d.getString("category"),d.optString("description"),d.getString("createdAt"))
                })
        }
    }
}
