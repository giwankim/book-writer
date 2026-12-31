plugins { alias(libs.plugins.kotlin.jvm); alias(libs.plugins.kotlin.spring); alias(libs.plugins.spring.boot) }
dependencies {
    implementation(project(":core-kotlin"))
    implementation(platform(libs.spring.boot.bom))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.reactor)
    implementation(libs.arrow.fx.coroutines)
    implementation(libs.arrow.resilience)
    runtimeOnly(libs.postgresql)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation(libs.kotest.runner)
    testImplementation(libs.kotest.assertions)
}
