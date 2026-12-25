import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    alias(libs.plugins.spring.boot) apply false
}

// Kept minimal on purpose.
subprojects {
    apply(plugin = "java-library")

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion = JavaLanguageVersion.of(25)
    }

    dependencies {
        "implementation"(platform(SpringBootPlugin.BOM_COORDINATES))
        "implementation"(platform(rootProject.libs.spring.modulith.bom))
        "testImplementation"("org.springframework.boot:spring-boot-starter-test")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        testLogging { events("passed", "skipped", "failed") }
        // The compile fence tests compile probe classes against their own slice's compile class path.
        val compileClasspath = project.extensions.getByType<SourceSetContainer>()["main"].compileClasspath
        inputs.files(compileClasspath).withPropertyName("sliceCompileClasspath")
        jvmArgumentProviders.add(CommandLineArgumentProvider { listOf("-Dslice.compile.classpath=" + compileClasspath.asPath) })
    }
}
