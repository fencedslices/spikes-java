plugins {
    id("shop.slice")
}

dependencies {
    // Only checkout's API module: checkout's implementation stays behind the compile fence.
    implementation(project(":checkout-api"))
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    implementation("org.springframework.modulith:spring-modulith-events-api")
    testImplementation(testFixtures(project(":shared-schema")))
    testImplementation("org.springframework.modulith:spring-modulith-events-core") // EventPublicationRepository, to check the registry
}
