dependencies {
    // Only the API module of checkout: the implementation stays behind the compile fence.
    implementation(project(":checkout-api"))
    implementation("org.springframework.modulith:spring-modulith-events-api")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
}
