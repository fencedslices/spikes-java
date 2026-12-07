plugins {
    id("shop.app")
}

dependencies {
    implementation(project(":checkout"))
    implementation(project(":payment"))
    implementation(project(":shipping"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springframework.modulith:spring-modulith-starter-core")
    implementation("org.springframework.modulith:spring-modulith-runtime")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
}

// PackagedAppTest starts the built jar in its own JVM.
val bootJar = tasks.named<org.springframework.boot.gradle.tasks.bundling.BootJar>("bootJar")
tasks.test {
    val appJar = bootJar.flatMap { it.archiveFile }
    inputs.file(appJar)
    jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dapp.jar=" + appJar.get().asFile.absolutePath) })
}
