plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":jkot-common"))
    implementation(project(":jkot-replay"))
    implementation(project(":jkot-diff"))
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.clikt)
    implementation(libs.slf4j.api)
    implementation(libs.logback.classic)
}
