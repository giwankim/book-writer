rootProject.name = "waybill"

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

include("domain", "eta", "courier-plugin", "service", "load")
include("labs", "labs-kotlin", "bench")
include("spring-app")
