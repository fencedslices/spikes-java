// A test library: other modules use it as testImplementation only.
dependencies {
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    // Each customizer applies only where its client is on the test class path.
    compileOnly("org.springframework.boot:spring-boot-restclient")
    compileOnly("org.springframework.boot:spring-boot-webclient")
    compileOnly("org.springframework:spring-webflux")
}
