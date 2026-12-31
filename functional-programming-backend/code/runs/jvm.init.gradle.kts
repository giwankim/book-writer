// Extra tasks and test output for the run scripts; the modules' own builds stay plain.
allprojects {
    plugins.withId("java") {
        val sets = extensions.getByType<SourceSetContainer>()
        for (name in listOf("main", "test")) {
            val runtime = sets[name].runtimeClasspath
            tasks.register("${name}Classpath") {
                dependsOn(runtime)
                doLast { println(runtime.asPath) }
            }
        }
        tasks.register("kotlinCompilerClasspath") {
            val version = "2.5.0"
            val compiler = configurations.detachedConfiguration(
                dependencies.create("org.jetbrains.kotlin:kotlin-compiler-embeddable:$version"),
            )
            doLast { println(compiler.asPath) }
        }
        tasks.withType<Test>().configureEach {
            addTestOutputListener { _, event -> if (event.destination.name == "StdOut") print(event.message) }
            addTestListener(object : TestListener {
                override fun beforeSuite(suite: TestDescriptor) = Unit
                override fun afterSuite(suite: TestDescriptor, result: TestResult) = Unit
                override fun beforeTest(test: TestDescriptor) = Unit
                override fun afterTest(test: TestDescriptor, result: TestResult) {
                    println("${result.resultType}  ${test.displayName}")
                }
            })
        }
    }
}
