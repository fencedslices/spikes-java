// Not a slice: only the __root migration, and the test fixtures every slice and the application share.
plugins {
    `java-library`
    `java-test-fixtures`
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
}

dependencies {
    testFixturesApi(platform("org.springframework.boot:spring-boot-dependencies:${libs.versions.spring.boot.get()}"))
    testFixturesApi("org.springframework.boot:spring-boot-testcontainers")
    testFixturesApi("org.testcontainers:testcontainers-postgresql")

    // The scenario cleanup hook: a Cucumber hook that reads Spring Modulith's publication registry.
    testFixturesImplementation(platform(libs.spring.modulith.bom))
    testFixturesImplementation(platform(libs.cucumber.bom))
    testFixturesImplementation("io.cucumber:cucumber-java")
    testFixturesImplementation("org.springframework:spring-jdbc")
    testFixturesImplementation("org.springframework:spring-test")
    testFixturesImplementation("org.springframework.modulith:spring-modulith-events-core")
    testFixturesImplementation("org.awaitility:awaitility")
    testFixturesImplementation("org.assertj:assertj-core")
}
