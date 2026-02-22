plugins {
    alias(libs.plugins.kotlin.jvm)
    `java-gradle-plugin`
}

gradlePlugin {
    plugins {
        create("jkot") {
            id = "com.jkot.testing"
            implementationClass = "com.jkot.gradle.JkotPlugin"
        }
    }
}

dependencies {
    implementation(libs.kotlin.stdlib)
}
