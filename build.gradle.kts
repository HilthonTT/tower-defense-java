plugins {
    java
    application
}

group = "com.hilthongames"
version = "0.3.0"

repositories { mavenCentral() }

dependencies {
    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.23.1")
    implementation("ch.qos.logback:logback-classic:1.6.8")
    implementation("org.bitbucket.b_c:jose4j:0.9.7")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    implementation("com.rabbitmq:amqp-client:5.38.0")

    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Same JDK locally and in Docker.
java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
application { mainClass = "com.hilthongames.backend.Main" }

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-serial,-processing,-classfile"))
}

tasks.test {
    useJUnitPlatform()
    // Tests share one database and one running server.
    outputs.upToDateWhen { false }
    testLogging { events("passed", "skipped", "failed"); showStandardStreams = false }
}
