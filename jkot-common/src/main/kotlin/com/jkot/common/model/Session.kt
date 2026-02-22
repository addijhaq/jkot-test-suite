package com.jkot.common.model

import kotlinx.serialization.Serializable

/**
 * A complete recorded request-response cycle including all dependency interactions.
 */
@Serializable
data class Session(
    val id: String,
    val recordedAt: Long,
    val appVersion: String,
    val entrypoint: String,
    val request: RecordedRequest,
    val response: RecordedResponse,
    val dependencyCalls: List<DependencyCall> = emptyList(),
    val metadata: SessionMetadata = SessionMetadata(),
)
