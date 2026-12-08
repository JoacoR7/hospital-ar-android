package com.hospitalar.android.data

import org.json.JSONObject
import com.hospitalar.android.data.dto.PatientRecordDTO
import com.hospitalar.android.data.dto.QrScanResultDTO
import com.hospitalar.android.data.dto.adapter.ClinicalRecordAdapter
import com.hospitalar.android.data.dto.adapter.PatientHistoryAdapter
import org.junit.Assert.*
import org.junit.Test

class PatientHistoryTest {
    private fun historia(json: String)=PatientHistoryAdapter.aModelo(PatientRecordDTO.desdeJson(JSONObject(json)))
    @Test fun mapsHistoryAndDocumentMetadataWithoutEmbeddingTheBinary() {
        val history=historia(("""{
          "patientId":"123e4567-e89b-12d3-a456-426614174000","displayName":"Paciente de prueba","admissionReason":"Observación",
          "entries":[{"title":"Evolución","body":"Información clínica completa","occurredAt":"2026-11-27T18:00:00Z","authorName":"Médico"}],
          "documents":[{"id":"123e4567-e89b-12d3-a456-426614174001","fileName":"historia.pdf","mediaType":"application/pdf",
          "sizeBytes":1234,"category":"CLINICAL_HISTORY","description":"Historia adjunta","createdAt":"2026-11-27T18:00:00Z"}]}"""))
        assertEquals("Información clínica completa",history.entries.single().body)
        assertEquals("Médico",history.entries.single().author)
        assertEquals("application/pdf",history.documents.single().mediaType)
        assertEquals(1234L,history.documents.single().sizeBytes)
        assertEquals("CLINICAL_HISTORY",history.documents.single().category)
    }
    @Test fun patientWithoutAttachmentsOrEntriesHasEmptyLists() {
        val history=historia(("""{"patientId":"123e4567-e89b-12d3-a456-426614174000","displayName":"Sin archivos"}"""))
        assertTrue(history.entries.isEmpty()); assertTrue(history.documents.isEmpty())
    }
    @Test fun clinicalQrExposesPatientIdToDoctorsWithoutAdminFields() {
        val record=ClinicalRecordAdapter.aModelo(QrScanResultDTO.desdeJson(JSONObject("""{"bed":{"visibleCode":"BED-22"},"patient":{
          "patientId":"123e4567-e89b-12d3-a456-426614174000","displayName":"Paciente","age":40,"sex":"Femenino"}}""")))
        assertEquals("123e4567-e89b-12d3-a456-426614174000",record.patientId)
    }
}
