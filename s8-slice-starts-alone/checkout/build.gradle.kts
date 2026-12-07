plugins {
    id("shop.slice-boot") // tried here: bootTestRun; payment tries the plain runAlone task
}

dependencies {
    api(project(":checkout-api"))
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
    testImplementation(testFixtures(project(":shared-schema")))
}
