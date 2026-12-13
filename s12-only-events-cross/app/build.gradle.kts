dependencies {
    implementation(project(":checkout"))
    implementation(project(":payment"))
    implementation("org.springframework.boot:spring-boot-starter")

    testImplementation("org.springframework.modulith:spring-modulith-starter-test") // ApplicationModules, verify()
}
