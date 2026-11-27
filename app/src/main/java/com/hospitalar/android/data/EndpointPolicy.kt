package com.hospitalar.android.data

import java.net.URI

object EndpointPolicy {
    fun validate(raw: String, debug: Boolean): String {
        val uri = try { URI(raw.trim().trimEnd('/')) } catch (_: Exception) { error("URL inválida.") }
        require(uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null) {
            "Ingresá una URL sin credenciales, parámetros ni fragmentos."
        }
        val local = uri.host == "localhost" || privateIpv4(uri.host)
        require(uri.scheme == "https" || (debug && uri.scheme == "http" && local)) {
            "Usá HTTPS. En desarrollo se admite HTTP sólo en IPs privadas o localhost."
        }
        return uri.toString()
    }

    private fun privateIpv4(host: String): Boolean {
        val bytes = host.split('.').map { it.toIntOrNull() ?: return false }
        if (bytes.size != 4 || bytes.any { it !in 0..255 }) return false
        return bytes[0] == 10 || bytes[0] == 127 ||
            (bytes[0] == 172 && bytes[1] in 16..31) || (bytes[0] == 192 && bytes[1] == 168)
    }
}
