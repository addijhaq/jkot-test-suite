rootProject.name = "jkot-test-suite"

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("gradle/libs.versions.toml"))
        }
    }
}

include(
    "jkot-common",
    "jkot-agent",
    "jkot-storage",
    "jkot-replay",
    "jkot-diff",
    "jkot-ci",
    "jkot-dashboard",
    "jkot-gradle-plugin",
)
