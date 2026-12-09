package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Cama informada en el resultado de un escaneo. */
data class ScanBedDTO(val visibleCode: String, val sector: String, val room: String) {
    companion object {
        fun desdeJson(json: JSONObject) = ScanBedDTO(
            json.optString("visibleCode").ifBlank { error("Cama sin código.") },
            json.optString("sector"), json.optString("room"))
    }
}
