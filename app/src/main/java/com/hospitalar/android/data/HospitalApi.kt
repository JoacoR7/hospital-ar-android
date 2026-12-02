package com.hospitalar.android.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID

class HospitalApi(private val base: String) {
    fun scan(qr: String, token: String?): ClinicalRecord {
        val uri = URI(qr)
        require(uri.scheme == "hospitalar" && uri.host == "bed" &&
            uri.path.matches(Regex("/[A-Za-z0-9_-]{1,128}")) && uri.query == null && uri.fragment == null) {
            "El QR no pertenece a Hospital AR."
        }
        return ClinicalRecord.parse(JSONObject(String(execute("/qr-scans",token,
            JSONObject().put("qrPublicId",qr).toString(),"QR inexistente o revocado."),Charsets.UTF_8)))
    }
    /** Login propio del backend local; el backend protegido usa OIDC. */
    fun login(username: String,password: String): LocalLogin {
        val json=JSONObject(String(execute("/auth/login",null,JSONObject().put("username",username)
            .put("password",password).put("client","MOBILE").toString(),
            "Este servidor no admite usuario y contraseña. Configurá el proveedor OIDC en Ajustes.",true),Charsets.UTF_8))
        return LocalLogin(json.getString("accessToken"),java.time.Instant.parse(json.getString("expiresAt")))
    }
    fun me(token: String): UserProfile {
        val profile=UserProfile.parse(JSONObject(String(execute("/me",token),Charsets.UTF_8)))
        check(profile.canUseApp) { "La app está disponible para los perfiles Médico y Enfermero." }
        return profile
    }
    fun history(patientId: String,token: String?): PatientHistory = PatientHistory.parse(JSONObject(
        String(execute("/patients/${id(patientId)}/clinical-history",token),Charsets.UTF_8)))
    fun document(patientId: String,documentId: String,token: String?): ByteArray =
        execute("/patients/${id(patientId)}/documents/${id(documentId)}/content",token)
    fun historyPdf(patientId: String,token: String?): ByteArray = execute("/patients/${id(patientId)}/clinical-history.pdf",token)
    private fun id(value: String)=UUID.fromString(value).toString()
    private fun execute(path: String,token: String?,body: String?=null,notFound: String="El archivo o paciente ya no está disponible.",
        login: Boolean=false): ByteArray {
        val connection = URI("$base$path").toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = if(body!=null) "POST" else "GET"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "*/*")
            if (!token.isNullOrBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
            if(body!=null) {
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            if (code == 401 && !login) throw UnauthorizedException("Iniciá sesión para consultar esta cama.")
            if (code !in 200..299) error(when (code) {
                401 -> "Usuario o contraseña incorrectos."
                403 -> if(login) "La app está disponible para los perfiles Médico y Enfermero." else "Tu usuario no tiene permiso para ver esta información."
                404 -> notFound
                429 -> if(login) "Demasiados intentos. Probá nuevamente en un minuto." else "Demasiadas consultas. Esperá unos segundos."
                else -> "No se pudo completar la consulta (HTTP $code)."
            })
            val limit=12*1024*1024
            require(connection.contentLengthLong<=limit) { "El archivo es demasiado grande para abrirlo en el celular." }
            return connection.inputStream.use { input ->
                java.io.ByteArrayOutputStream().use { output ->
                    val buffer=ByteArray(8192)
                    var count=input.read(buffer)
                    while(count!=-1) {
                        require(output.size()+count<=limit) { "El archivo es demasiado grande para abrirlo en el celular." }
                        output.write(buffer,0,count); count=input.read(buffer)
                    }
                    output.toByteArray()
                }
            }
        } finally { connection.disconnect() }
    }
}
