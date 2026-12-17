plugins {
    java
    application
}

// JavaFX comes in a separate version for every operating system; this picks the one for this computer.
val javafxVersion = "21.0.7"
val os = System.getProperty("os.name").lowercase()
val arm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
val platform = when {
    os.contains("win") -> "win"
    os.contains("mac") -> if (arm) "mac-aarch64" else "mac"
    else -> if (arm) "linux-aarch64" else "linux"
}

dependencies {
    implementation(project(":rules"))
    implementation("com.fasterxml.jackson.core:jackson-databind:2.23.1")
    for (part in listOf("base", "graphics", "controls")) {
        implementation("org.openjfx:javafx-$part:$javafxVersion:$platform") { isTransitive = false }
    }
    testImplementation(testFixtures(project(":rules")))
}

application {
    mainClass = "com.hilthongames.towerdefense.client.Main"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}
