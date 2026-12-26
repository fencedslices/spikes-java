rootProject.name = "s16-http-no-self-calls"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

include("checkout", "payment", "app", "http-test-guard")
