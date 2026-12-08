package com.hospitalar.android.security

import android.app.Activity
import android.content.Intent
import android.net.Uri
import com.hospitalar.android.data.model.LocalLogin
import com.hospitalar.android.data.model.UserProfile
import net.openid.appauth.*
import java.time.Instant

/** Los tokens viven sólo en memoria: al cerrar el proceso hay que volver a ingresar. AppAuth maneja PKCE y state. */
class LoginSession(private val activity: Activity) {
    private val service = AuthorizationService(activity)
    private var state = AuthState()
    private var pending: AuthorizationRequest? = null
    private var local: LocalLogin? = null
    /** Se asigna recién cuando el servidor confirma un perfil habilitado para la app. */
    var profile: UserProfile? = null
        private set
    fun abrir(user: UserProfile, login: LocalLogin? = null) { local = login; profile = user }
    fun iniciarOidc(issuer: String, client: String, onError: (String) -> Unit) {
        require(issuer.startsWith("https://")) { "El proveedor OIDC debe usar HTTPS." }
        AuthorizationServiceConfiguration.fetchFromIssuer(Uri.parse(issuer)) { config, error ->
            if (config == null) { onError(error?.errorDescription ?: "No se pudo contactar al proveedor OIDC."); return@fetchFromIssuer }
            val request = AuthorizationRequest.Builder(config, client, ResponseTypeValues.CODE,
                Uri.parse("hospitalar://oauth2redirect")).setScope("openid profile").build()
            pending = request
            activity.startActivityForResult(service.getAuthorizationRequestIntent(request), REQUEST)
        }
    }
    fun completarOidc(data: Intent?, done: (String?) -> Unit) {
        if (data == null) { done("Inicio de sesión cancelado."); return }
        val response = AuthorizationResponse.fromIntent(data)
        val error = AuthorizationException.fromIntent(data)
        val request = pending
        pending = null
        if (response == null || request == null || response.state != request.state) {
            done(error?.errorDescription ?: "No se pudo validar el inicio de sesión."); return
        }
        state = AuthState(response, error)
        service.performTokenRequest(response.createTokenExchangeRequest()) { token, exception ->
            state.update(token, exception)
            done(if (token != null) null else "No se pudo obtener la sesión.")
        }
    }
    fun obtenerToken(callback: (String?, String?) -> Unit) {
        local?.let {
            if (it.expiresAt.isAfter(Instant.now())) callback(it.token, null)
            else { cerrar(); callback(null, "La sesión venció. Volvé a iniciar sesión.") }
            return
        }
        if (!state.isAuthorized) { callback(null, "Iniciá sesión para consultar las camas."); return }
        state.performActionWithFreshTokens(service) { token, _, exception ->
            callback(token, if (exception != null) "La sesión venció. Volvé a iniciar sesión." else null)
        }
    }
    fun cerrar() { state = AuthState(); pending = null; local = null; profile = null }
    fun liberar() { service.dispose() }
    companion object { const val REQUEST = 71 }
}
