plugins {
    kotlin("jvm") version "2.5.0" apply false
    kotlin("plugin.spring") version "2.5.0" apply false
    id("org.springframework.boot") version "4.2.1" apply false
}

subprojects {
    repositories { mavenCentral() }

    // ./gradlew :core-java:run -Pmain=nightjar.ch01.SequentialStayPage --args="..."
    plugins.withId("application") {
        extensions.configure<JavaApplication> {
            mainClass.set(providers.gradleProperty("main").orElse("not.set"))
        }
    }
    plugins.withId("java") {
        extensions.configure<JavaPluginExtension> {
            toolchain {
                languageVersion.set(JavaLanguageVersion.of(if (project.name == "structured") 27 else 25))
            }
        }
    }
}
