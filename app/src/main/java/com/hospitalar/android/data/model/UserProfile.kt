package com.hospitalar.android.data.model

/** Perfil informado por el servidor. Sólo adapta la pantalla: los permisos los aplica el backend. */
data class UserProfile(val name: String, val roles: Set<String>) {
    val medical get() = "MEDICO" in roles
    val canUseApp get() = medical || "ENFERMERO" in roles
    val roleLabel get() = if (medical) "Médico" else "Enfermero"
}
