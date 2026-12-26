import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    `java-library`
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.findVersion("java").get().requiredVersion)
    }
}

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    implementation(platform(libs.findLibrary("spring-modulith-bom").get()))

    // What a slice needs to test itself: its own migrations on its own PostgreSQL.
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jdbc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-flyway")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
    testImplementation("org.springframework.modulith:spring-modulith-starter-jdbc")
    testRuntimeOnly("org.springframework.modulith:spring-modulith-runtime")
    testRuntimeOnly("org.flywaydb:flyway-database-postgresql")
    testRuntimeOnly("org.postgresql:postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Query methods bind their arguments by parameter name.
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("-parameters") }

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "skipped", "failed") }
}
