package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Pedido de escaneo que se envía a POST /qr-scans. */
data class QrScanDTO(val qrPublicId: String) {
    fun aJson(): JSONObject = JSONObject().put("qrPublicId", qrPublicId)
}
