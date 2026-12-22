plugins {
    id("io.micronaut.build.internal.views-module")
}

dependencies {
    annotationProcessor(mnValidation.micronaut.validation.processor)

    api(projects.micronautViewsCore)
    api(libs.managed.soy) {
        exclude(group = "org.json", module = "json")
        exclude(group = "com.google.code.gson", module = "gson")
    }

    constraints {
        runtimeOnly("com.google.guava:guava:33.7.2-jre") {
            because("GHSA-xxph-c9ww-hj94")
        }
        runtimeOnly("com.google.code.gson:gson:2.15.0") {
            because("Older gson versions have security vulnerabilities")
        }
    }

    implementation(mnGrpc.protobuf.java) // apply com.google.protobuf:protobuf-java directly because the version brought transitively contains a vulnerable version.
    implementation(libs.org.json)
    compileOnly(mn.micronaut.management)
    compileOnly(mnValidation.micronaut.validation)
    compileOnly(mn.micronaut.http)

    testCompileOnly(mn.micronaut.inject.groovy)
    testAnnotationProcessor(mnValidation.micronaut.validation.processor)
    testAnnotationProcessor(mn.micronaut.inject.java)

    testImplementation(mnSerde.micronaut.serde.jackson)
    testImplementation(mn.micronaut.http.client)
    testImplementation(mn.micronaut.http.server.netty)
    testImplementation(mn.micronaut.management)
    testImplementation(mnValidation.micronaut.validation)
    testImplementation(mn.snakeyaml)
    testImplementation(mnTest.micronaut.test.junit5)
    testRuntimeOnly(mnTest.junit.jupiter.engine)
}

