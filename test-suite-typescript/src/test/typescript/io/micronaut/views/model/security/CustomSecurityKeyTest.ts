import { Property } from "java:io.micronaut.context.annotation";
import { HttpRequest } from "java:io.micronaut.http";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";

@Property({ name: "spec.name", value: "SecurityViewModelProcessorSpec" })
@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@Property({ name: "micronaut.security.views-model-decorator.security-key", value: "securitycustom" })
@MicronautTest
export class CustomSecurityKeyTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Test
    async aCustomSecurityPropertyNameCanBeInjectedToTheModel(): Promise<void> {
        const html = await this.httpClient.retrieve(HttpRequest.GET("/").basicAuth("john", "secret"));
        Assertions.assertFalse(html!.includes("User: john"));
        Assertions.assertTrue(html!.includes("Custom: john"));
    }
}
