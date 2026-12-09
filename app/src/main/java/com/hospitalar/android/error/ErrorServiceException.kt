package com.hospitalar.android.error

/** Error informado por el servidor o por la validación de la respuesta, con un mensaje listo para mostrar. */
open class ErrorServiceException(message: String, val status: Int? = null) : IllegalStateException(message)
