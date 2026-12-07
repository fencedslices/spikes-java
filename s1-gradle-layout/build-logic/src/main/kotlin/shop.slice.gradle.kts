import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    `java-library`
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.findVersion("java").get().requiredVersion)
    }
}

dependencies {
    implementation(platform(SpringBootPlugin.BOM_COORDINATES))
    implementation(platform(libs.findLibrary("spring-modulith-bom").get()))
    implementation("org.springframework:spring-context")
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// One test task per JUnit tag; the plain `test` task runs the tests without one of these tags.
val testTags = listOf("module")

tasks.test {
    useJUnitPlatform { excludeTags(*testTags.toTypedArray()) }
}

testTags.forEach { tag ->
    val tagged = tasks.register<Test>("${tag}Test") {
        description = "Runs the tests tagged '$tag'."
        group = "verification"
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath
        useJUnitPlatform { includeTags(tag) }
        shouldRunAfter(tasks.test)
    }
    tasks.check { dependsOn(tagged) }
}
