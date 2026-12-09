package com.hospitalar.android.data.model

data class PatientHistory(val patientId: String, val name: String, val reason: String,
    val entries: List<HistoryEntry>, val documents: List<PatientDocument>)
