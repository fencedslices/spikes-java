pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "s8-slice-starts-alone"
include("shared-schema", "checkout-api", "checkout", "payment", "app")
