dependencies {
    api(project(":payment-api"))
    // Only checkout's API module: checkout's implementation is not on payment's compile class path.
    implementation(project(":checkout-api"))
    implementation("org.springframework.modulith:spring-modulith-events-api") // @ApplicationModuleListener

    testImplementation("org.springframework.modulith:spring-modulith-starter-test") // @ApplicationModuleTest, Scenario
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc") // transactions, which the listener needs
    testRuntimeOnly("com.h2database:h2") // in memory; payment has no tables
}
