rootProject.name = "s12-only-events-cross"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

include("checkout-api", "checkout", "payment-api", "payment", "app")
