plugins {
    // Downloads the JDK named in build.gradle.kts when it is not installed.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "tower-defense"
include("rules", "backend", "client")
