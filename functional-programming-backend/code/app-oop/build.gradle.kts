plugins { java; alias(libs.plugins.spring.boot) }
dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    runtimeOnly(libs.postgresql)
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation(libs.vavr)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
