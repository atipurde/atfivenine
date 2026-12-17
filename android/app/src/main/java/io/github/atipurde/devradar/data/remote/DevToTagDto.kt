package io.github.atipurde.devradar.data.remote

import kotlinx.serialization.Serializable

@Serializable
data class DevToTagDto(
    val id: Long,
    val name: String
)
