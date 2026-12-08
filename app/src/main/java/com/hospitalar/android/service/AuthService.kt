package com.hospitalar.android.service

import com.hospitalar.android.data.dto.LoginDTO
import com.hospitalar.android.data.dto.LoginResultDTO
import com.hospitalar.android.data.dto.ProfileDTO
import com.hospitalar.android.data.dto.adapter.LocalLoginAdapter
import com.hospitalar.android.data.dto.adapter.UserProfileAdapter
import com.hospitalar.android.data.model.LocalLogin
import com.hospitalar.android.data.model.UserProfile
import org.json.JSONObject

class AuthService(private val cliente: HttpClient) {
    constructor(base: String) : this(HttpClient(base))

    /** Login propio del backend local; el backend protegido usa OIDC. */
    fun iniciarSesion(username: String, password: String): LocalLogin {
        val json = cliente.ejecutarTexto("/auth/login", null, LoginDTO(username, password).aJson().toString(),
            "Este servidor no admite usuario y contraseña. Configurá el proveedor OIDC en Ajustes.", true)
        return LocalLoginAdapter.aModelo(LoginResultDTO.desdeJson(JSONObject(json)))
    }

    /** Perfil del usuario de la sesión; sólo Médico y Enfermero pueden usar la app. */
    fun perfilActual(token: String): UserProfile {
        val perfil = UserProfileAdapter.aModelo(ProfileDTO.desdeJson(JSONObject(cliente.ejecutarTexto("/me", token))))
        check(perfil.canUseApp) { "La app está disponible para los perfiles Médico y Enfermero." }
        return perfil
    }
}
