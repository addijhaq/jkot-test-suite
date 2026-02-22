plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":jkot-common"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zjsonpatch)
    implementation(libs.slf4j.api)
    implementation(libs.logback.classic)
}
