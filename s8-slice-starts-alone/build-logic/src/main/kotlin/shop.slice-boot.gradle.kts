import org.springframework.boot.gradle.tasks.bundling.BootJar
import org.springframework.boot.gradle.tasks.run.BootRun

// A slice that starts alone with the Boot plugin's bootTestRun. It builds no Boot jar or image.
plugins {
    id("shop.slice")
    id("org.springframework.boot")
}

tasks.named<BootRun>("bootTestRun") {
    mainClass = "example.shop.Test${project.name.replaceFirstChar(Char::uppercase)}Application"
}
tasks.named<BootJar>("bootJar") { enabled = false }
tasks.named("bootBuildImage") { enabled = false }
