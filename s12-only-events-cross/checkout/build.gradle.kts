dependencies {
    api(project(":checkout-api"))
    // Only payment's API module: payment's implementation is not on checkout's compile class path.
    implementation(project(":payment-api"))
    implementation("org.springframework.modulith:spring-modulith-events-api") // @ApplicationModuleListener
}
