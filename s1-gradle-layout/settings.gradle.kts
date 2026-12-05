pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "s1-gradle-layout"
include("app", "checkout", "payment", "shipping")
