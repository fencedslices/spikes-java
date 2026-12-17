dependencies {
    api(project(":payment-api"))
    // Only checkout's API module: checkout's implementation is not on payment's compile class path.
    implementation(project(":checkout-api"))
    implementation("org.springframework.modulith:spring-modulith-events-api") // @ApplicationModuleListener
}
