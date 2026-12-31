plugins { java; alias(libs.plugins.jmh) }
dependencies {
    implementation(project(":core-java"))
    implementation(libs.vavr)
}
