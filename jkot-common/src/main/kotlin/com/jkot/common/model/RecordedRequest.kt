package com.jkot.common.model

import kotlinx.serialization.Serializable

@Serializable
data class RecordedRequest(
    val method: String,
    val path: String,
    val headers: Map<String, List<String>> = emptyMap(),
    val queryParams: Map<String, List<String>> = emptyMap(),
    val body: String? = null,
    val contentType: String? = null,
)
