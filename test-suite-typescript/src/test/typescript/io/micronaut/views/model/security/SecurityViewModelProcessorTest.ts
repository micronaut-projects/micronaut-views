import { BeanContext } from "java:io.micronaut.context";
import { Property } from "java:io.micronaut.context.annotation";
import { HttpRequest } from "java:io.micronaut.http";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { SecurityViewModelProcessor } from "java:io.micronaut.views.model.security";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";

@Property({ name: "spec.name", value: "SecurityViewModelProcessorSpec" })
@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@MicronautTest
export class SecurityViewModelProcessorTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Inject
    private beanContext!: BeanContext;

    @Test
    byDefaultSecurityViewsModelDecoratorBeanExists(): void {
        Assertions.assertTrue(this.beanContext.containsBean(SecurityViewModelProcessor));
    }

    @Test
    async securityPropertyIsInjectedToTheModel(): Promise<void> {
        const html = await this.httpClient.retrieve(HttpRequest.GET("/").basicAuth("john", "secret"));
        Assertions.assertTrue(html!.includes("User: john email: john@email.com"));
        Assertions.assertTrue(html!.includes("Developing Microservices"));
    }
}
