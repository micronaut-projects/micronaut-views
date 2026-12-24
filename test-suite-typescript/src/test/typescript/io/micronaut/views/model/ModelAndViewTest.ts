import { BeanContext } from "java:io.micronaut.context";
import { Property } from "java:io.micronaut.context.annotation";
import { HttpStatus } from "java:io.micronaut.http";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { HttpClientResponseException } from "java:io.micronaut.http.client.exceptions";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { ConfigViewModelProcessor } from "./ConfigViewModelProcessor";

@Property({ name: "spec.name", value: "ModelAndViewSpec" })
@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@Property({ name: "micronaut.security.views-model-decorator.enabled", value: "false" })
@Property({ name: "micronaut.application.name", value: "test" })
@Property({ name: "micronaut.security.enabled", value: "false" })
@MicronautTest
export class ModelAndViewTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Inject
    private beanContext!: BeanContext;

    @Test
    async aViewModelCanBeAnyObject(): Promise<void> {
        const html = await this.httpClient.retrieve("/");
        Assertions.assertTrue(html!.includes("<h1>fruit: apple</h1>"));
        Assertions.assertTrue(html!.includes("<h1>color: red</h1>"));
    }

    @Test
    async returningANullModelCausesA404(): Promise<void> {
        try {
            await this.httpClient.retrieve("/null");
        } catch (e) {
            Assertions.assertTrue(e instanceof HttpClientResponseException);
            Assertions.assertEquals(HttpStatus.NOT_FOUND, (e as HttpClientResponseException).getStatus());
            return;
        }
        Assertions.fail("a null model is answered with a 404");
    }

    @Test
    async aViewModelCanBeAMap(): Promise<void> {
        const html = await this.httpClient.retrieve("/map");
        Assertions.assertTrue(html!.includes("<h1>fruit: orange</h1>"));
        Assertions.assertTrue(html!.includes("<h1>color: orange</h1>"));
    }

    @Test
    async modelsCanBeDynamicallyEnhanced(): Promise<void> {
        Assertions.assertTrue(this.beanContext.containsBean(ConfigViewModelProcessor));
        const html = await this.httpClient.retrieve("/processor");
        Assertions.assertTrue(html!.includes("<h1>config: test</h1>"));
    }
}
