rootProject.name = "s14-generated-code-changes"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

// Holds the generator rule of the generator-rule variant.
includeBuild("build-logic")

// generator-rule changes the classes while they are generated; regex, the earlier way, changes the written files. Both run the same tests.
include("generator-rule", "regex")
