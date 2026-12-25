dependencies {
    api(project(":checkout-events"))
    // Only payment's events module: payment's implementation is not on checkout's compile class path.
    implementation(project(":payment-events"))
    implementation("org.springframework.modulith:spring-modulith-events-api") // @ApplicationModuleListener
}
