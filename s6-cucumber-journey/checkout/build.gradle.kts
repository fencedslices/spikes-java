plugins {
    id("shop.slice")
}

dependencies {
    api(project(":checkout-api"))
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    testImplementation(testFixtures(project(":shared-schema")))
    testImplementation("org.junit.platform:junit-platform-testkit") // ScenarioCleanupFailureTest
}
