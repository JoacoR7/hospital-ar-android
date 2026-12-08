package com.hospitalar.android.service

import com.hospitalar.android.data.dto.QrScanDTO
import com.hospitalar.android.data.dto.QrScanResultDTO
import com.hospitalar.android.data.dto.adapter.ClinicalRecordAdapter
import com.hospitalar.android.data.model.ClinicalRecord
import org.json.JSONObject
import java.net.URI

class QrScanService(private val cliente: HttpClient) {
    constructor(base: String) : this(HttpClient(base))

    /** Valida que el QR sea de Hospital AR y consulta la ficha actual de la cama. */
    fun escanear(qr: String, token: String?): ClinicalRecord {
        validarQr(qr)
        val json = cliente.ejecutarTexto("/qr-scans", token, QrScanDTO(qr).aJson().toString(), "QR inexistente o revocado.")
        return ClinicalRecordAdapter.aModelo(QrScanResultDTO.desdeJson(JSONObject(json)))
    }

    private fun validarQr(qr: String) {
        val uri = URI(qr)
        require(uri.scheme == "hospitalar" && uri.host == "bed" &&
            uri.path.matches(Regex("/[A-Za-z0-9_-]{1,128}")) && uri.query == null && uri.fragment == null) {
            "El QR no pertenece a Hospital AR."
        }
    }
}
