package com.jkot.agent.config

import com.jkot.common.config.AgentMode
import com.jkot.common.config.JkotConfig

/**
 * Parses agent configuration from system properties and agent arguments.
 *
 * Configuration sources (in priority order):
 * 1. System properties: -Djkot.mode=record, -Djkot.storage.url=http://..., etc.
 * 2. Agent argument string (key=value pairs separated by commas)
 * 3. Defaults
 */
object AgentConfigParser {

    fun parse(agentArgs: String?): JkotConfig {
        val argMap = parseArgs(agentArgs)

        return JkotConfig(
            mode = resolveMode(argMap),
            storageUrl = resolve("storage.url", argMap),
            storageDir = resolve("storage.dir", argMap) ?: "./jkot-sessions",
            sampleRate = resolve("sample.rate", argMap)?.toDoubleOrNull() ?: 1.0,
            appVersion = resolve("app.version", argMap) ?: detectAppVersion(),
        )
    }

    private fun resolveMode(argMap: Map<String, String>): AgentMode {
        val modeStr = resolve("mode", argMap) ?: "record"
        return when (modeStr.lowercase()) {
            "record" -> AgentMode.RECORD
            "replay" -> AgentMode.REPLAY
            "disabled", "off" -> AgentMode.DISABLED
            else -> AgentMode.RECORD
        }
    }

    private fun resolve(key: String, argMap: Map<String, String>): String? {
        // System property takes precedence
        System.getProperty("jkot.$key")?.let { return it }
        // Then agent args
        argMap[key]?.let { return it }
        return null
    }

    private fun parseArgs(agentArgs: String?): Map<String, String> {
        if (agentArgs.isNullOrBlank()) return emptyMap()
        return agentArgs.split(",")
            .mapNotNull { part ->
                val eqIndex = part.indexOf('=')
                if (eqIndex > 0) {
                    part.substring(0, eqIndex).trim() to part.substring(eqIndex + 1).trim()
                } else {
                    null
                }
            }
            .toMap()
    }

    private fun detectAppVersion(): String {
        // Try to detect git SHA from common locations
        return System.getProperty("jkot.app.version")
            ?: System.getenv("GIT_SHA")
            ?: System.getenv("APP_VERSION")
            ?: "unknown"
    }
}
