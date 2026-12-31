plugins { java; scala; alias(libs.plugins.jmh) }
dependencies {
    implementation(project(":core-java"))
    implementation(project(":core-kotlin"))
    implementation(project(":app-zio"))
    implementation(libs.scala3.library)
    implementation(libs.zio)
    implementation(libs.postgresql)
}
jmh {
    fork = 2
    warmupIterations = 4
    iterations = 5
    warmup = "500ms"
    timeOnIteration = "500ms"
    profilers.add("gc")
    resultFormat = "JSON"
}
