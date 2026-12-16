plugins {
    java
    application
}

group = "com.hilthongames"
version = "0.3.0"

repositories { mavenCentral() }

dependencies {
    implementation("org.postgresql:postgresql:42.7.7")
    implementation("com.zaxxer:HikariCP:5.1.0")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.18.2")
    implementation("ch.qos.logback:logback-classic:1.5.16")
    implementation("org.bitbucket.b_c:jose4j:0.9.6")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("com.rabbitmq:amqp-client:5.22.0")

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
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
