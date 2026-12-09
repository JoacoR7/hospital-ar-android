package com.hospitalar.android.data.model

data class PatientDocument(val id: String, val name: String, val mediaType: String, val sizeBytes: Long,
    val category: String, val description: String, val createdAt: String)
