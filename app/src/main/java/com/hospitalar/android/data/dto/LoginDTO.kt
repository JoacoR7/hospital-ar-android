package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Credenciales que se envían a POST /auth/login del backend local. */
data class LoginDTO(val username: String, val password: String, val client: String = "MOBILE") {
    fun aJson(): JSONObject = JSONObject().put("username", username).put("password", password).put("client", client)
}
