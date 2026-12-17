plugins {
    java
    application
}

dependencies {
    implementation(project(":rules"))
    implementation("org.postgresql:postgresql:42.7.15")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.23.1")
    implementation("ch.qos.logback:logback-classic:1.6.8")
    implementation("org.bitbucket.b_c:jose4j:0.9.7")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    implementation("com.rabbitmq:amqp-client:5.38.0")

    testImplementation(testFixtures(project(":rules")))
}

application { mainClass = "com.hilthongames.towerdefense.backend.Main" }

tasks.test {
    // Tests share one database and one running server, which Gradle does not know about.
    outputs.upToDateWhen { false }
}
