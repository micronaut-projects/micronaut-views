import { Property } from "java:io.micronaut.context.annotation";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";

@Property({ name: "micronaut.security.enabled", value: "false" })
@Property({ name: "spec.name", value: "soy" })
@Property({ name: "micronaut.views.velocity.enabled", value: "false" })
@MicronautTest
export class SoyTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Test
    async invokingSoyRendersSoyTemplateFromAControllerReturningAMap(): Promise<void> {
        const html = await this.httpClient.retrieve("/soy");
        Assertions.assertTrue(html!.includes("<h1>username: <span>sgammon</span></h1>"), html!);
    }
}
