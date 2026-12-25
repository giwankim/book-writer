plugins { java; application }
dependencies { implementation(project(":common")) }

// StructuredTaskScope is a preview API on this JDK.
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("--enable-preview") }
application { applicationDefaultJvmArgs = listOf("--enable-preview") }
