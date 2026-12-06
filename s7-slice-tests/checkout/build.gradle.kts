plugins {
    id("shop.slice")
}

dependencies {
    api(project(":checkout-api"))
    implementation("org.springframework.boot:spring-boot-starter-data-jdbc")
}
