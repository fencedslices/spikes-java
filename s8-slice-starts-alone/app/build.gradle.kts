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
}

// The test class path gets shared-schema through the test fixtures anyway, so a test checks the packaged jar.
val bootJar = tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar")
tasks.test {
    val appJar = bootJar.flatMap { it.archiveFile }
    inputs.file(appJar)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dapp.jar=" + appJar.get().asFile.absolutePath) })
}
