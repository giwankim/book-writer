plugins { scala; application }

val scalac: Configuration by configurations.creating

dependencies {
    implementation(libs.scala3.library)
    implementation(libs.zio)
    implementation(libs.zio.http)
    implementation(libs.zio.json)
    implementation(libs.postgresql)
    testImplementation(libs.zio.test)
    testRuntimeOnly(libs.zio.test.junit)
    testRuntimeOnly(libs.junit.launcher)
    scalac(libs.scala3.compiler)
}

application {
    mainClass = "fairground.zio.Main"
    applicationDefaultJvmArgs =
        listOf("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
}

// Braces everywhere, and `if (x) a else b`: the Scala 3 spelling closest to Java and Kotlin.
tasks.withType<ScalaCompile>().configureEach {
    scalaCompileOptions.additionalParameters =
        listOf("-no-indent", "-old-syntax", "-deprecation", "-feature", "-Wunused:all")
}

// The run scripts start the small programs in src/test without going through Gradle.
tasks.register("labClasspath") {
    dependsOn("testClasses")
    val main = sourceSets.main.get().runtimeClasspath
    val lab = sourceSets.test.get().runtimeClasspath
    val compiler = scalac.incoming.files
    val out = layout.buildDirectory
    outputs.upToDateWhen { false }
    doLast {
        out.file("main.classpath").get().asFile.writeText(main.asPath)
        out.file("lab.classpath").get().asFile.writeText(lab.asPath)
        out.file("scalac.classpath").get().asFile.writeText(compiler.asPath)
    }
}
