plugins {
    scala
    id("io.micronaut.build.internal.views-tests")
}

val scalaLibraryVersion = libs.versions.scala.get()

dependencies {
    // The compiler plugin does the work of the annotation processor. It is published once per full Scala version.
    scalaCompilerPlugins(libs.micronaut.inject.scala)
    // The compiler plugin runs the processors it finds on the compile classpath, not on an annotation processor path
    testCompileOnly(mnValidation.micronaut.validation.processor)
    testCompileOnly(mnSerde.micronaut.serde.processor)

    testImplementation(libs.scala3.library)
    testRuntimeOnly(libs.micronaut.runtime.scala)

    testImplementation(mnValidation.micronaut.validation)

    testImplementation(mnTest.junit.jupiter.api)
    testImplementation(mnTest.micronaut.test.junit5)
    testRuntimeOnly(mnTest.junit.jupiter.engine)

    testImplementation(mn.micronaut.management)
    testImplementation(mn.micronaut.http.server.netty)
    testImplementation(mn.micronaut.http.client)
    testRuntimeOnly(mnLogging.logback.classic)

    testImplementation(mnSecurity.micronaut.security)
    testImplementation(mnSerde.micronaut.serde.api)
    testImplementation(mnSerde.micronaut.serde.jackson)
    testImplementation(projects.micronautViewsHtmx)
    testImplementation(projects.micronautViewsVelocity)
    testImplementation(projects.micronautViewsCore)
    testImplementation(projects.micronautViewsTurbo)
    testImplementation(projects.micronautViewsSoy)
    testImplementation(projects.micronautViewsHandlebars)
    testImplementation(projects.micronautViewsThymeleaf)
    testImplementation(projects.micronautViewsFieldset)
}

// The compiler plugin runs processors from the compile classpath, so they need their runtime dependencies there, and
// jars rather than classes directories, because they are found through META-INF/services
configurations.named("testCompileClasspath") {
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
    }
}

// Gradle derives the compiler from the scala3-library on the classpath, and the compiler plugin only works with the
// Scala version it was built for, so no dependency may change that version. The zinc configuration holds the
// incremental compiler of Gradle, which needs Scala 2.13.
configurations.configureEach {
    if (name != "zinc") {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.scala-lang") {
                useVersion(scalaLibraryVersion)
                because("the Micronaut compiler plugin only works with the Scala version it was built for")
            }
        }
    }
}

tasks.withType<ScalaCompile>().configureEach {
    // Without this Gradle asks for Java 8 bytecode, which Scala 3.9 rejects
    scalaCompileOptions.additionalParameters.add("-release:25")
    // The compiler plugin uses the javax.lang.model API, which the compiler process does not always load by itself
    scalaCompileOptions.forkOptions.jvmArgs = listOf("--add-modules=java.compiler")
}

// The fieldset documentation examples render forms with the Thymeleaf fragments of the fieldset test suite
tasks.named<ProcessResources>("processTestResources") {
    from(rootProject.file("test-suite-thymeleaf-fieldset/src/test/resources/views/fieldset")) {
        into("views/fieldset")
        exclude("*.md")
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}
