pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "s7-slice-tests"
include("checkout-api", "checkout", "payment", "app")
