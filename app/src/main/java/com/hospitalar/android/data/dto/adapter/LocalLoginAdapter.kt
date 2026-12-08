package com.hospitalar.android.data.dto.adapter

import com.hospitalar.android.data.dto.LoginResultDTO
import com.hospitalar.android.data.model.LocalLogin
import java.time.Instant

object LocalLoginAdapter : BaseAdapter<LocalLogin, LoginResultDTO> {
    override fun aModelo(dto: LoginResultDTO) = LocalLogin(dto.accessToken, Instant.parse(dto.expiresAt))
}
