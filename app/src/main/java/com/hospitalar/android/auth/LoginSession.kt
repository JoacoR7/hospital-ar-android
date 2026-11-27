package com.hospitalar.android.auth

import android.app.Activity
import android.content.Intent
import android.net.Uri
import net.openid.appauth.*

/** Tokens live only in memory; closing the process requires a new login. AppAuth handles PKCE and state. */
class LoginSession(private val activity: Activity) {
    private val service = AuthorizationService(activity)
    private var state = AuthState()
    private var pending: AuthorizationRequest? = null
    fun login(issuer: String, client: String, onError: (String) -> Unit) {
        require(issuer.startsWith("https://")) { "El proveedor OIDC debe usar HTTPS." }
        AuthorizationServiceConfiguration.fetchFromIssuer(Uri.parse(issuer)) { config, error ->
            if (config == null) { onError(error?.errorDescription ?: "No se pudo contactar al proveedor OIDC."); return@fetchFromIssuer }
            val request = AuthorizationRequest.Builder(config, client, ResponseTypeValues.CODE,
                Uri.parse("hospitalar://oauth2redirect")).setScope("openid profile").build()
            pending = request
            activity.startActivityForResult(service.getAuthorizationRequestIntent(request), REQUEST)
        }
    }
    fun complete(data: Intent?, done: (String?) -> Unit) {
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
    fun token(callback: (String?, String?) -> Unit) {
        if (!state.isAuthorized) { callback(null, null); return }
        state.performActionWithFreshTokens(service) { token, _, exception ->
            callback(token, if (exception != null) "La sesión venció. Volvé a iniciar sesión." else null)
        }
    }
    fun logout() { state = AuthState(); pending = null }
    fun close() { service.dispose() }
    companion object { const val REQUEST = 71 }
}
