package com.jkot.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class DiffStatus {
    PASS,
    FAIL,
    NOISE,
}

@Serializable
enum class DiffType {
    ADDED,
    REMOVED,
    CHANGED,
}

@Serializable
data class Diff(
    val path: String,
    val type: DiffType,
    val expected: String? = null,
    val actual: String? = null,
    val noiseScore: Float = 0f,
)

@Serializable
data class DiffResult(
    val sessionId: String,
    val status: DiffStatus,
    val diffs: List<Diff> = emptyList(),
    val baselineResponse: RecordedResponse,
    val actualResponse: RecordedResponse,
)
