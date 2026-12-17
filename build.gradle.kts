allprojects {
    group = "com.hilthongames"
    version = "0.3.0"
}

subprojects {
    repositories { mavenCentral() }

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> {
            // Same JDK locally and in Docker.
            toolchain { languageVersion = JavaLanguageVersion.of(21) }
        }
        dependencies {
            "testImplementation"(platform("org.junit:junit-bom:6.1.3"))
            "testImplementation"("org.junit.jupiter:junit-jupiter")
            "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
        }
    }
    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-serial,-processing,-classfile"))
    }
    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        testLogging { events("passed", "skipped", "failed"); showStandardStreams = false }
    }
}
