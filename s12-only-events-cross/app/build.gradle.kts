dependencies {
    implementation(project(":checkout"))
    implementation(project(":payment"))
    implementation("org.springframework.modulith:spring-modulith-starter-jdbc") // event registry, @ApplicationModule
    implementation("org.springframework.boot:spring-boot-starter-jdbc") // DataSource, transactions, JdbcClient
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.modulith:spring-modulith-starter-test") // ApplicationModules, verify()
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql")
}
