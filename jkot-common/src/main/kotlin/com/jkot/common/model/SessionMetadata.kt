package com.jkot.common.model

import kotlinx.serialization.Serializable

@Serializable
data class SessionMetadata(
    val codePaths: Set<String> = emptySet(),
    val recordDurationMs: Long = 0,
    val agentVersion: String = "0.1.0",
)
