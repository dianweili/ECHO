package com.echo.network

import kotlinx.serialization.Serializable

@Serializable
data class ApiInfo(
    val id: String,
    val name: String,
    val provider: String,
    val model: String,
)
