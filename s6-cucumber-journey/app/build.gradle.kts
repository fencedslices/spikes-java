plugins {
    id("shop.app")
}

dependencies {
    implementation(project(":checkout"))
    implementation(project(":payment"))
    runtimeOnly(project(":shared-schema"))
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.modulith:spring-modulith-starter-core")
    implementation("org.springframework.modulith:spring-modulith-starter-jdbc")
    runtimeOnly("org.springframework.modulith:spring-modulith-runtime")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    testImplementation(testFixtures(project(":shared-schema")))
    testImplementation("org.springframework.modulith:spring-modulith-events-core") // MockedClockTest
}

