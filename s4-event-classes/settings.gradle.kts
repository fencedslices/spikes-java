rootProject.name = "s4-event-classes"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

include("checkout-api", "checkout", "payment", "app")
