package com.hospitalar.android.data.dto.adapter

import com.hospitalar.android.data.dto.ProfileDTO
import com.hospitalar.android.data.model.UserProfile

object UserProfileAdapter : BaseAdapter<UserProfile, ProfileDTO> {
    override fun aModelo(dto: ProfileDTO) = UserProfile(dto.displayName, dto.roles.toSet())
}
