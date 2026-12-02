package com.hospitalar.android.data

import org.json.JSONObject

/** Perfil informado por el servidor. Sólo adapta la pantalla: los permisos los aplica el backend. */
data class UserProfile(val name: String,val roles: Set<String>) {
    val medical get()="MEDICO" in roles
    val canUseApp get()=medical || "ENFERMERO" in roles
    val roleLabel get()=if(medical) "Médico" else "Enfermero"
    companion object {
        fun parse(json: JSONObject): UserProfile {
            val roles=json.optJSONArray("roles")
            return UserProfile(json.getString("displayName"),
                if(roles==null) emptySet() else (0 until roles.length()).map { roles.getString(it) }.toSet())
        }
    }
}
data class LocalLogin(val token: String,val expiresAt: java.time.Instant)
/** La sesión falta o venció. */
class UnauthorizedException(message: String): IllegalStateException(message)
