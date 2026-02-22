package com.jkot.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class DependencyType {
    JDBC,
    REDIS,
    HTTP,
    KAFKA,
    GRPC,
    OTHER,
}

@Serializable
data class DependencyCall(
    val sequence: Int,
    val type: DependencyType,
    val target: String,
    val request: String,
    val response: String,
    val durationMs: Long,
    val threadName: String,
)
