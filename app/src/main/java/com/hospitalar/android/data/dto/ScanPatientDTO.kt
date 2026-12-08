package com.hospitalar.android.data.dto

import org.json.JSONArray
import org.json.JSONObject

/**
 * Paciente informado en el resultado de un escaneo.
 * Las listas son null cuando el servidor omite el módulo porque el perfil no puede verlo.
 */
data class ScanPatientDTO(
    val patientId: String?, val displayName: String, val age: Int, val sex: String, val admissionReason: String,
    val vitalSigns: VitalSignsDTO, val baseConditions: List<String>?, val dailyEvolution: List<String>?,
    val currentTreatment: List<String>?, val indications: List<String>?, val positiveStudies: List<String>?,
    val clinicalUpdatedAt: String
) {
    companion object {
        fun desdeJson(json: JSONObject) = ScanPatientDTO(
            json.optString("patientId").takeIf { it.isNotBlank() && it != "null" },
            json.optString("displayName"), json.optInt("age"), json.optString("sex"), json.optString("admissionReason"),
            VitalSignsDTO.desdeJson(json.optJSONObject("vitalSigns")),
            lista(json.optJSONArray("baseConditions")), lista(json.optJSONArray("dailyEvolution")),
            lista(json.optJSONArray("currentTreatment")), lista(json.optJSONArray("indications")),
            lista(json.optJSONArray("positiveStudies")), json.optString("clinicalUpdatedAt"))

        private fun lista(array: JSONArray?): List<String>? = array?.let { (0 until it.length()).map(it::optString) }
    }
}
