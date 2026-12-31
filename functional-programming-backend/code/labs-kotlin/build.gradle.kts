plugins { alias(libs.plugins.kotlin.jvm); alias(libs.plugins.jmh) }
dependencies {
    implementation(project(":core-kotlin"))
    implementation(libs.arrow.core)
    implementation(libs.arrow.fx.coroutines)
    implementation(libs.arrow.resilience)
    implementation(libs.coroutines.core)
    implementation(libs.collections.immutable)
}
