dependencies {
    implementation(project(":domain"))
    implementation(project(":eta"))
    implementation(project(":service"))
    implementation(project(":load"))
    implementation(project(":labs-kotlin"))
    implementation(libs.jol)
    implementation(libs.fastutil)
    implementation(libs.caffeine)
    implementation(libs.hdrhistogram)
}
