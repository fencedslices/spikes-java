plugins {
    id("shop.app")
}

dependencies {
    implementation(project(":checkout"))
    implementation(project(":payment"))
    implementation(project(":shipping"))
    implementation("org.springframework.boot:spring-boot-starter")
    implementation("org.springframework.modulith:spring-modulith-starter-core")
    implementation("org.springframework.modulith:spring-modulith-runtime")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
}
apply(plugin = "org.springframework.boot")
