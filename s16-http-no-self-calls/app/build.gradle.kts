dependencies {
    implementation(project(":checkout"))
    implementation(project(":payment"))
    implementation("org.springframework.boot:spring-boot-starter") // SpringApplication

    testImplementation("org.springframework.modulith:spring-modulith-starter-test") // ApplicationModules, verify()
    testImplementation("org.springframework.boot:spring-boot-starter-restclient") // RestClient, RestTemplate
    testImplementation("org.springframework.boot:spring-boot-starter-webclient") // WebClient
    testImplementation("org.springframework.boot:spring-boot-resttestclient") // TestRestTemplate
}
