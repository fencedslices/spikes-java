// A test library: other modules use it as testImplementation only.
dependencies {
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    compileOnly("org.springframework.boot:spring-boot-http-client") // HttpClientSettings, InetAddressFilter
}
