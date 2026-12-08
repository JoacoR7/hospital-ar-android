package com.hospitalar.android.data.model

/** Ficha de la cama escaneada, lista para mostrarse en la tarjeta AR. */
data class ClinicalRecord(
    val bed: String, val location: String, val name: String,
    val demographics: String, val updated: String, val modules: List<ClinicalModule>, val patientId: String? = null
)
