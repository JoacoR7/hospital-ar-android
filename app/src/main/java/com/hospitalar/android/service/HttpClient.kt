package com.hospitalar.android.service

import com.hospitalar.android.error.ErrorServiceException
import com.hospitalar.android.error.UnauthorizedException
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI

/** Cliente HTTP común a todos los servicios: arma el pedido y traduce los errores del servidor. */
class HttpClient(private val base: String) {
    fun ejecutar(path: String, token: String?, body: String? = null,
        noEncontrado: String = "El archivo o paciente ya no está disponible.", login: Boolean = false): ByteArray {
        val connection = URI("$base$path").toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = if (body != null) "POST" else "GET"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "*/*")
            if (!token.isNullOrBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            if (code == 401 && !login) throw UnauthorizedException("Iniciá sesión para consultar esta cama.")
            if (code !in 200..299) throw ErrorServiceException(mensajeDeError(code, noEncontrado, login), code)
            require(connection.contentLengthLong <= LIMITE) { "El archivo es demasiado grande para abrirlo en el celular." }
            return connection.inputStream.use { input ->
                ByteArrayOutputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var count = input.read(buffer)
                    while (count != -1) {
                        require(output.size() + count <= LIMITE) { "El archivo es demasiado grande para abrirlo en el celular." }
                        output.write(buffer, 0, count); count = input.read(buffer)
                    }
                    output.toByteArray()
                }
            }
        } finally { connection.disconnect() }
    }

    fun ejecutarTexto(path: String, token: String?, body: String? = null,
        noEncontrado: String = "El archivo o paciente ya no está disponible.", login: Boolean = false): String =
        String(ejecutar(path, token, body, noEncontrado, login), Charsets.UTF_8)

    private fun mensajeDeError(code: Int, noEncontrado: String, login: Boolean) = when (code) {
        401 -> "Usuario o contraseña incorrectos."
        403 -> if (login) "La app está disponible para los perfiles Médico y Enfermero." else "Tu usuario no tiene permiso para ver esta información."
        404 -> noEncontrado
        429 -> if (login) "Demasiados intentos. Probá nuevamente en un minuto." else "Demasiadas consultas. Esperá unos segundos."
        else -> "No se pudo completar la consulta (HTTP $code)."
    }

    private companion object {
        const val LIMITE = 12 * 1024 * 1024
    }
}
