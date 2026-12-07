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

    // What a slice needs to test itself and to start alone: its own migrations on its own PostgreSQL.
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-flyway")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
    testImplementation("org.springframework.modulith:spring-modulith-starter-jdbc")
    testRuntimeOnly("org.springframework.modulith:spring-modulith-runtime")
    testRuntimeOnly("org.flywaydb:flyway-database-postgresql")
    testRuntimeOnly("org.postgresql:postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // Cucumber acceptance tests: run through the JUnit Platform suite engine, Spring context per run.
    testImplementation(platform(libs.findLibrary("cucumber-bom").get()))
    testImplementation("io.cucumber:cucumber-java")
    testImplementation("io.cucumber:cucumber-spring")
    testImplementation("io.cucumber:cucumber-junit-platform-engine")
    testImplementation("org.junit.platform:junit-platform-suite")
    testImplementation("org.springframework.boot:spring-boot-resttestclient")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}

// The Boot plugin adds -parameters only where it is applied; a slice's web controllers need it too.
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.add("-parameters")
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("passed", "skipped", "failed") }
}

// The slice's test-only application class, by convention: example.shop.Test<Slice>Application.
val testApplication = "example.shop.Test${project.name.replaceFirstChar(Char::uppercase)}Application"

// Start the slice alone without the Boot plugin: a plain JavaExec on the test runtime class path.
// Only for a project that has the test application class (not for API modules or app).
if (file("src/test/java/" + testApplication.replace('.', '/') + ".java").exists()) tasks.register<JavaExec>("runAlone") {
    group = "application"
    description = "Starts this slice alone with its test-only application class."
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass = testApplication
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
}
