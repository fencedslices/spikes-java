rootProject.name = "s4-event-classes"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

// Holds the generator rule that checkout-api's event classes are built with.
includeBuild("build-logic")

include("checkout-api", "checkout", "payment", "app")
