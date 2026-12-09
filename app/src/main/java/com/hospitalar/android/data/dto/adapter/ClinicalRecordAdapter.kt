package com.hospitalar.android.data.dto.adapter

import com.hospitalar.android.data.dto.QrScanResultDTO
import com.hospitalar.android.data.dto.ScanPatientDTO
import com.hospitalar.android.data.model.ClinicalModule
import com.hospitalar.android.data.model.ClinicalRecord

object ClinicalRecordAdapter : BaseAdapter<ClinicalRecord, QrScanResultDTO> {
    override fun aModelo(dto: QrScanResultDTO): ClinicalRecord {
        val location = listOf(dto.bed.sector, dto.bed.room).filter(String::isNotBlank).joinToString(" · ")
        val patient = dto.patient ?: return ClinicalRecord(dto.bed.visibleCode, location, "Sin paciente asignado", "",
            dto.scannedAt, listOf(ClinicalModule("Estado de cama", dto.outcome)))
        return ClinicalRecord(dto.bed.visibleCode, location, patient.displayName,
            "${patient.age} años · ${patient.sex}", patient.clinicalUpdatedAt, modulos(patient), patient.patientId)
    }

    // El servidor omite los módulos que el perfil no puede ver; una lista vacía sí se muestra.
    private fun modulos(patient: ScanPatientDTO): List<ClinicalModule> = listOfNotNull(
        ClinicalModule("Resumen", patient.admissionReason.ifBlank { "Sin registro." }),
        ClinicalModule("Signos vitales", signosVitales(patient)),
        lista("Patologías", patient.baseConditions),
        lista("Evolución diaria", patient.dailyEvolution),
        lista("Tratamiento", patient.currentTreatment),
        lista("Indicaciones", patient.indications),
        lista("Estudios positivos", patient.positiveStudies))

    private fun lista(title: String, items: List<String>?): ClinicalModule? = items?.let {
        ClinicalModule(title, it.filter(String::isNotBlank).joinToString("\n\n") { item -> "• $item" }
            .ifBlank { "Sin datos registrados." })
    }

    private fun signosVitales(patient: ScanPatientDTO): String {
        val vitals = patient.vitalSigns
        return listOf("Frecuencia cardíaca" to vitals.heartRate, "Presión arterial" to vitals.bloodPressure,
            "Temperatura" to vitals.temperature, "Saturación de oxígeno" to vitals.oxygenSaturation,
            "Frecuencia respiratoria" to vitals.respiratoryRate).joinToString("\n\n") { (label, value) ->
            "$label\n${value.ifBlank { "Sin registro" }}"
        }
    }
}
