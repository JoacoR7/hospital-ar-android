package com.hospitalar.android.data.model

import java.time.Instant

/** Sesión obtenida con usuario y contraseña en el backend local. */
data class LocalLogin(val token: String, val expiresAt: Instant)
