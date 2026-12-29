import { Property } from "java:io.micronaut.context.annotation";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";

@Property({ name: "micronaut.security.enabled", value: "false" })
@Property({ name: "spec.name", value: "soy" })
@Property({ name: "micronaut.views.soy.renaming-enabled", value: "true" })
@Property({ name: "micronaut.views.velocity.enabled", value: "false" })
@MicronautTest
export class SoyRenamingTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Test
    async cssClassesAreRenamedWithTheRenamingMap(): Promise<void> {
        const html = await this.httpClient.retrieve("/soy/renaming");
        Assertions.assertTrue(html!.includes('<div class="a-b-c a-b-c-d">Renamed</div>'), html!);
    }
}
