pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "s15-sql-own-tables"
include("shared-schema", "checkout", "payment")
