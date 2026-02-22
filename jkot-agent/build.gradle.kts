plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.shadowjar)
}

dependencies {
    implementation(project(":jkot-common"))
    implementation(libs.bytebuddy)
    implementation(libs.bytebuddy.agent)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.slf4j.api)
    implementation(libs.logback.classic)
}

tasks.jar {
    manifest {
        attributes(
            "Premain-Class" to "com.jkot.agent.JkotAgent",
            "Agent-Class" to "com.jkot.agent.JkotAgent",
            "Can-Redefine-Classes" to "true",
            "Can-Retransform-Classes" to "true",
        )
    }
}

tasks.shadowJar {
    archiveClassifier.set("all")
    relocate("net.bytebuddy", "com.jkot.shaded.bytebuddy")
    mergeServiceFiles()
}
