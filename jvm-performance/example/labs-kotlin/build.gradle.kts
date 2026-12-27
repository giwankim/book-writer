plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(project(":domain"))
    api(project(":eta"))
    implementation(libs.fastutil)
    implementation(libs.jol)
}
