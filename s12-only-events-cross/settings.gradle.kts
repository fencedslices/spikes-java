rootProject.name = "s12-only-events-cross"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

include("checkout-events", "checkout", "payment-events", "payment", "app")
