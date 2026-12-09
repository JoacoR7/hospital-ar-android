package com.hospitalar.android.data.dto.adapter

import com.hospitalar.android.data.dto.PatientRecordDTO
import com.hospitalar.android.data.model.HistoryEntry
import com.hospitalar.android.data.model.PatientDocument
import com.hospitalar.android.data.model.PatientHistory

object PatientHistoryAdapter : BaseAdapter<PatientHistory, PatientRecordDTO> {
    override fun aModelo(dto: PatientRecordDTO) = PatientHistory(dto.patientId, dto.displayName, dto.admissionReason,
        dto.entries.map { HistoryEntry(it.title, it.body, it.occurredAt, it.authorName) },
        dto.documents.map { PatientDocument(it.id, it.fileName, it.mediaType, it.sizeBytes, it.category, it.description, it.createdAt) })
}
