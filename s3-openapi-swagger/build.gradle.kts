import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.openapi.generator)
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    // Also needed to compile: the generated code imports io.swagger.v3.oas.annotations, which springdoc brings.
    implementation(libs.springdoc.webmvc.ui)

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

openApiGenerate {
    generatorName = "spring"
    library = "spring-boot"
    inputSpec = layout.projectDirectory.file("src/main/resources/static/contracts/checkout.yaml")
    outputDir = layout.buildDirectory.dir("generated/openapi")
    apiPackage = "example.shop.checkout.api"
    modelPackage = "example.shop.checkout.api.model"
    cleanupOutput = true
    configOptions = mapOf(
        "interfaceOnly" to "true",
        "useSpringBoot4" to "true",
        "useJackson3" to "true",
        "useTags" to "true",
        "skipDefaultInterface" to "true",
        "hideGenerationTimestamp" to "true",
        "openApiNullable" to "false",
        "useRecords" to "true",
        "configPackage" to "example.shop.checkout.api.configuration",
    )
}

// The generated sources come in through the task's output, with no dependsOn.
sourceSets.main {
    java.srcDir(tasks.openApiGenerate)
}

tasks.test {
    useJUnitPlatform()
}
