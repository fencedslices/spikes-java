plugins {
    id("shop.slice-boot") // starts alone with the Boot plugin's bootTestRun
}

dependencies {
    api(project(":checkout-api"))
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    testImplementation(testFixtures(project(":shared-schema")))
}
