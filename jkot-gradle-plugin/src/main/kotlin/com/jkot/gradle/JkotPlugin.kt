package com.jkot.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Gradle plugin for integrating JKOT into a project.
 *
 * Usage:
 * ```kotlin
 * plugins {
 *     id("com.jkot.testing") version "0.1.0"
 * }
 *
 * jkot {
 *     sampleRate = 0.1
 *     storageUrl = "http://jkot-storage:8081"
 * }
 * ```
 */
class JkotPlugin : Plugin<Project> {

    override fun apply(project: Project) {
        val extension = project.extensions.create("jkot", JkotExtension::class.java)

        project.tasks.register("jkotRecord") {
            it.group = "jkot"
            it.description = "Run the application with JKOT recording agent attached"
        }

        project.tasks.register("jkotReplay") {
            it.group = "jkot"
            it.description = "Replay recorded sessions against the current application code"
        }

        project.tasks.register("jkotReport") {
            it.group = "jkot"
            it.description = "Generate a JKOT regression report"
        }
    }
}

open class JkotExtension {
    var sampleRate: Double = 1.0
    var storageUrl: String = "http://localhost:8081"
    var storageDir: String = "./jkot-sessions"
    var parallelism: Int = 4
    var ignorePaths: List<String> = emptyList()
}
