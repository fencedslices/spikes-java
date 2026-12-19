dependencies {
    api(project(":checkoutevents"))
    // Only payment's events module: payment's implementation is not on checkout's compile class path.
    implementation(project(":paymentevents"))
    implementation("org.springframework.modulith:spring-modulith-events-api") // @ApplicationModuleListener
}
