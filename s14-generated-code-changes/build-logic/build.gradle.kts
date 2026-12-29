plugins {
    `java-library`
}

group = "example.build"

java.toolchain.languageVersion = JavaLanguageVersion.of(25)

dependencies {
    // The jsonschema2pojo Gradle plugin brings the generator at run time.
    compileOnly(libs.jsonschema2pojo.core)
}
