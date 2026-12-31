plugins { alias(libs.plugins.kotlin.jvm) }
dependencies {
    implementation(project(":core-kotlin"))
    implementation(libs.coroutines.core)
}
