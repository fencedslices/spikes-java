rootProject.name = "s12-only-events-cross"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

include("checkoutevents", "checkout", "paymentevents", "payment", "app")
