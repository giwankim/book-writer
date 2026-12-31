plugins { alias(libs.plugins.kotlin.jvm); alias(libs.plugins.kotlin.spring) }
dependencies {
    implementation(project(":core-kotlin"))
    implementation(platform(libs.spring.boot.bom))
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation(libs.vavr)
    runtimeOnly(libs.postgresql)
}
