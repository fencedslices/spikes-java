dependencies {
    api(project(":payment-events"))
    // Only checkout's events module: checkout's implementation is not on payment's compile class path.
    implementation(project(":checkout-events"))
    implementation("org.springframework.modulith:spring-modulith-events-api") // @ApplicationModuleListener

    testImplementation("org.springframework.modulith:spring-modulith-starter-test") // @ApplicationModuleTest, Scenario
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc") // transactions, which the listener needs
    testRuntimeOnly("com.h2database:h2") // in memory; payment has no tables
}
