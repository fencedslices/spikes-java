pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "s6-cucumber-journey"
include("shared-schema", "checkout-api", "checkout", "payment", "app")
