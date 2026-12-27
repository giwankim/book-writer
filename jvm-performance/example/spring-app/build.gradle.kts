import org.springframework.boot.gradle.plugin.SpringBootPlugin

plugins {
    alias(libs.plugins.kotlin.jvm)
    kotlin("plugin.spring") version "2.5.0"
    id("org.springframework.boot") version "4.2.1"
}

val coordinates = SpringBootPlugin.BOM_COORDINATES

dependencies {
    implementation(platform(coordinates))
    implementation(project(":domain"))
    implementation(project(":eta"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation(libs.caffeine)
    implementation(kotlin("reflect"))
    testImplementation(project(":service"))
    testImplementation(project(":load"))
}

val launcher = javaToolchains.launcherFor(java.toolchain)

// build/extracted/spring-app.jar and lib/: no nested jars at run time.
val extract = tasks.register<Exec>("extract") {
    val jar = tasks.bootJar.flatMap { it.archiveFile }
    val target = layout.buildDirectory.dir("extracted")
    inputs.file(jar)
    outputs.dir(target)
    doFirst { delete(target) }
    executable = launcher.get().executablePath.asFile.path
    args(
        "-Djarmode=tools", "-jar", jar.get().asFile.path,
        "extract", "--destination", target.get().asFile.path,
    )
}

tasks.named<Sync>("stage") {
    enabled = false
    dependsOn(extract)
}

tasks.test {
    val plugin = project(":courier-plugin")
    inputs.files(plugin.tasks.named<Jar>("jar"))
    systemProperty(
        "waybill.courierJar",
        plugin.layout.buildDirectory
            .file("libs/courier-plugin.jar").get().asFile.path,
    )
}
