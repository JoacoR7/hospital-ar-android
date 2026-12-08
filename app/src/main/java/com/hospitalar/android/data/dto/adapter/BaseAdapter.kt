package com.hospitalar.android.data.dto.adapter

/** Convierte la respuesta del servidor (D) en el modelo que usa la pantalla (M). */
interface BaseAdapter<M, D> {
    fun aModelo(dto: D): M
}
