package com.hospitalar.android.data.dto

import org.json.JSONObject

/** Respuesta de GET /me. */
data class ProfileDTO(val displayName: String, val roles: List<String>) {
    companion object {
        fun desdeJson(json: JSONObject): ProfileDTO {
            val roles = json.optJSONArray("roles")
            return ProfileDTO(json.getString("displayName"),
                if (roles == null) emptyList() else (0 until roles.length()).map { roles.getString(it) })
        }
    }
}
