import org.jsonschema2pojo.gradle.JsonSchemaExtension

plugins {
    alias(libs.plugins.jsonschema2pojo) apply false
}

// Every subproject generates the same classes from the same schemas and runs the same tests.
// Only the change to the generated code, in the subproject's own build file, differs.
subprojects {
    apply(plugin = "java-library")
    apply(plugin = "org.jsonschema2pojo")

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion = JavaLanguageVersion.of(25)
    }

    // The generator settings of spike S4.
    extensions.configure<JsonSchemaExtension> {
        setSource(rootProject.files("schemas"))
        targetPackage = "example.shop.checkout"
        setAnnotationStyle("jackson3")
        includeJsr303Annotations = true
        useJakartaValidation = true
        dateTimeType = "java.time.Instant"
        includeSetters = false
        includeConstructors = true
        includeAllPropertiesConstructor = true
        setIncludeConstructorPropertiesAnnotation(true)
    }

    extensions.configure<SourceSetContainer> {
        named("test") { java.srcDir(rootProject.file("tests")) }
    }

    dependencies {
        "implementation"(platform(rootProject.libs.spring.boot.dependencies))
        // The schemas name these marker interfaces in "javaInterfaces".
        "api"(rootProject.libs.jmolecules.events)
        "api"(rootProject.libs.jmolecules.ddd)
        "api"("com.fasterxml.jackson.core:jackson-annotations")
        "api"("jakarta.validation:jakarta.validation-api")

        "testImplementation"("tools.jackson.core:jackson-databind")
        "testImplementation"("org.junit.jupiter:junit-jupiter")
        "testImplementation"("org.assertj:assertj-core")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        testLogging { events("passed", "skipped", "failed") }
    }
}
