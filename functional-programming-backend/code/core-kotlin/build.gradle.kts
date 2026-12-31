plugins { alias(libs.plugins.kotlin.jvm); `java-library` }
dependencies {
    api(libs.arrow.core)
    testImplementation(libs.kotest.runner)
    testImplementation(libs.kotest.property)
    testImplementation(libs.kotest.assertions)
}
