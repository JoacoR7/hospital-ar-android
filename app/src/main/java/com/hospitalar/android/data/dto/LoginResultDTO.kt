package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Respuesta de POST /auth/login. */
data class LoginResultDTO(val accessToken: String, val expiresAt: String) {
    companion object {
        fun desdeJson(json: JSONObject) = LoginResultDTO(json.getString("accessToken"), json.getString("expiresAt"))
    }
}
