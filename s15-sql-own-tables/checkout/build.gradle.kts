plugins {
    id("shop.slice")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    testImplementation(testFixtures(project(":shared-schema")))
}
