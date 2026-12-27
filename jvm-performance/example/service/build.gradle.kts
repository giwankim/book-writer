dependencies {
    api(project(":domain"))
    testImplementation(project(":load"))
}

tasks.test {
    val plugin = project(":courier-plugin").tasks.named<Jar>("jar")
    inputs.files(plugin)
    systemProperty(
        "waybill.courierJar",
        project(":courier-plugin").layout.buildDirectory
            .file("libs/courier-plugin.jar").get().asFile.path,
    )
}
