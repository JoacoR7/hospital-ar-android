package com.hospitalar.android.data

import org.json.JSONObject

data class ClinicalModule(val title: String, val body: String)
data class ClinicalRecord(
    val bed: String, val location: String, val name: String,
    val demographics: String, val updated: String, val modules: List<ClinicalModule>, val patientId: String? = null
) {
    companion object {
        fun parse(json: JSONObject): ClinicalRecord {
            val bed = json.optJSONObject("bed") ?: error("Respuesta sin cama.")
            val patient = json.optJSONObject("patient")
            val code = bed.optString("visibleCode").ifBlank { error("Cama sin código.") }
            val location = listOf(bed.optString("sector"), bed.optString("room"))
                .filter(String::isNotBlank).joinToString(" · ")
            if (patient == null) return ClinicalRecord(code, location, "Sin paciente asignado", "",
                json.optString("scannedAt"), listOf(ClinicalModule("Estado de cama", json.optString("outcome"))))
            val vitals = patient.optJSONObject("vitalSigns") ?: JSONObject()
            fun list(key: String): String {
                val array = patient.optJSONArray(key) ?: return "Sin datos registrados."
                return (0 until array.length()).map { array.optString(it) }.filter(String::isNotBlank)
                    .joinToString("\n\n") { "• $it" }.ifBlank { "Sin datos registrados." }
            }
            val vitalText = listOf("heartRate" to "Frecuencia cardíaca", "bloodPressure" to "Presión arterial",
                "temperature" to "Temperatura", "oxygenSaturation" to "Saturación de oxígeno",
                "respiratoryRate" to "Frecuencia respiratoria").joinToString("\n\n") { (key, label) ->
                "$label\n${vitals.optString(key).ifBlank { "Sin registro" }}"
            }
            return ClinicalRecord(code, location, patient.optString("displayName"),
                "${patient.optInt("age")} años · ${patient.optString("sex")}",
                patient.optString("clinicalUpdatedAt"), listOf(
                    ClinicalModule("Resumen", patient.optString("admissionReason").ifBlank { "Sin registro." }),
                    ClinicalModule("Signos vitales", vitalText),
                    ClinicalModule("Patologías", list("baseConditions")),
                    ClinicalModule("Evolución diaria", list("dailyEvolution")),
                    ClinicalModule("Tratamiento", list("currentTreatment")),
                    ClinicalModule("Indicaciones", list("indications")),
                    ClinicalModule("Estudios positivos", list("positiveStudies"))
            ),patient.optString("patientId").takeIf { it.isNotBlank() && it!="null" })
        }
    }
}
