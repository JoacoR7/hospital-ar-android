package com.hospitalar.android.service

import com.hospitalar.android.data.dto.PatientRecordDTO
import com.hospitalar.android.data.dto.adapter.PatientHistoryAdapter
import com.hospitalar.android.data.model.PatientHistory
import org.json.JSONObject
import java.util.UUID

/** Historia clínica y archivos del paciente. */
class PatientRecordService(private val cliente: HttpClient) {
    constructor(base: String) : this(HttpClient(base))

    fun historia(patientId: String, token: String?): PatientHistory = PatientHistoryAdapter.aModelo(PatientRecordDTO.desdeJson(
        JSONObject(cliente.ejecutarTexto("/patients/${id(patientId)}/clinical-history", token))))

    fun documento(patientId: String, documentId: String, token: String?): ByteArray =
        cliente.ejecutar("/patients/${id(patientId)}/documents/${id(documentId)}/content", token)

    fun historiaPdf(patientId: String, token: String?): ByteArray =
        cliente.ejecutar("/patients/${id(patientId)}/clinical-history.pdf", token)

    private fun id(value: String) = UUID.fromString(value).toString()
}
