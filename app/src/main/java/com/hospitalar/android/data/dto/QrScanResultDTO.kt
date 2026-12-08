package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Respuesta de POST /qr-scans. */
data class QrScanResultDTO(val outcome: String, val bed: ScanBedDTO, val patient: ScanPatientDTO?, val scannedAt: String) {
    companion object {
        fun desdeJson(json: JSONObject) = QrScanResultDTO(
            json.optString("outcome"),
            ScanBedDTO.desdeJson(json.optJSONObject("bed") ?: error("Respuesta sin cama.")),
            json.optJSONObject("patient")?.let(ScanPatientDTO::desdeJson),
            json.optString("scannedAt"))
    }
}
