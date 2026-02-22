package com.jkot.common.config

import kotlinx.serialization.Serializable

@Serializable
enum class AgentMode {
    RECORD,
    REPLAY,
    DISABLED,
}

@Serializable
data class JkotConfig(
    val mode: AgentMode = AgentMode.RECORD,
    val storageUrl: String? = null,
    val storageDir: String = "./jkot-sessions",
    val sampleRate: Double = 1.0,
    val appVersion: String = "unknown",
    val ignorePaths: List<String> = emptyList(),
    val noiseRules: NoiseRules = NoiseRules(),
)

@Serializable
data class NoiseRules(
    val ignoreJsonPaths: List<String> = listOf(
        "$.timestamp",
        "$.requestId",
        "$.traceId",
    ),
    val numericTolerance: Double = 0.0,
    val ignoreArrayOrder: Boolean = false,
)
