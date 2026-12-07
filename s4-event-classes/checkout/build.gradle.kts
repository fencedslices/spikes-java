dependencies {
    api(project(":checkout-api"))
    implementation("org.springframework:spring-context") // @Service, ApplicationEventPublisher
    implementation("org.springframework:spring-tx") // @Transactional
}
