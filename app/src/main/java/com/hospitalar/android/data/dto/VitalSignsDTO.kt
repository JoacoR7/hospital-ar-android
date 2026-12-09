package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Signos vitales del paciente; un valor vacío significa que no hay registro. */
data class VitalSignsDTO(val heartRate: String, val bloodPressure: String, val temperature: String,
    val oxygenSaturation: String, val respiratoryRate: String) {
    companion object {
        fun desdeJson(json: JSONObject?): VitalSignsDTO {
            val vitals = json ?: JSONObject()
            return VitalSignsDTO(vitals.optString("heartRate"), vitals.optString("bloodPressure"),
                vitals.optString("temperature"), vitals.optString("oxygenSaturation"), vitals.optString("respiratoryRate"))
        }
    }
}
