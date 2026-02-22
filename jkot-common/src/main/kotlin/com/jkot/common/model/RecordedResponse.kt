package com.jkot.common.model

import kotlinx.serialization.Serializable

@Serializable
data class RecordedResponse(
    val statusCode: Int,
    val headers: Map<String, List<String>> = emptyMap(),
    val body: String? = null,
    val contentType: String? = null,
)
