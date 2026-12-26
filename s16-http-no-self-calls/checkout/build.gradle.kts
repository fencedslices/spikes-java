dependencies {
    implementation("org.springframework.boot:spring-boot-starter-restclient") // RestClient.Builder

    testImplementation("org.springframework.modulith:spring-modulith-starter-test") // @ApplicationModuleTest
    testImplementation("org.springframework.boot:spring-boot-starter-restclient-test") // MockRestServiceServer
}
