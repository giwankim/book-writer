rootProject.name = "fairground"

dependencyResolutionManagement {
    repositories { mavenCentral() }
}

include(
    "bench",
    "bank-sim",
    "core-java", "core-kotlin",
    "app-oop", "app-kotlin", "app-zio",
    "plan",
    "labs-java", "labs-kotlin", "labs-tx",
)
