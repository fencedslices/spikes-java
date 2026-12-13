dependencies {
    // Only checkout's API module: checkout's implementation is not on payment's compile class path.
    implementation(project(":checkout-api"))
    implementation("org.springframework.modulith:spring-modulith-events-api") // @ApplicationModuleListener
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-tx")
    testImplementation(gradleTestKit())
}

// A copy of this build's sources, in which PaymentCompileFenceTest runs a nested Gradle build.
val fenceFixture = layout.buildDirectory.dir("fence-fixture")
val copyFenceFixture = tasks.register<Sync>("copyFenceFixture") {
    from(rootDir) {
        include("settings.gradle.kts", "build.gradle.kts", "gradle.properties", "gradle/libs.versions.toml")
        include("*/build.gradle.kts", "checkout-api/src/main/**", "checkout/src/main/**", "payment/src/main/**")
    }
    into(fenceFixture)
}

tasks.test {
    inputs.files(copyFenceFixture).withPropertyName("fenceFixture")
    val fixtureDir = layout.buildDirectory.dir("fence-fixture")
    // TestKit's own Gradle home, kept out of build/ so that clean does not download everything again.
    val testKitDir = rootDir.resolve(".gradle/testkit").path
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        listOf("-Dfence.fixture=" + fixtureDir.get().asFile, "-Dfence.testkit=" + testKitDir)
    })
}
