package com.hospitalar.android.error

/** La sesión falta o venció. */
class UnauthorizedException(message: String) : ErrorServiceException(message, 401)
