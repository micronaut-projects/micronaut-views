import { Property } from "java:io.micronaut.context.annotation";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { Assertions } from "java:org.junit.jupiter.api";
import { ParameterizedTest } from "java:org.junit.jupiter.params";
import { ValueSource } from "java:org.junit.jupiter.params.provider";

@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@Property({ name: "micronaut.security.enabled", value: "false" })
@Property({ name: "spec.name", value: "ViewsControllerTest" })
@MicronautTest
export class ViewsControllerTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @ParameterizedTest
    @ValueSource({ strings: ["/views", "/views/pojo", "/views/modelAndView"] })
    async aViewCanBeRenderedFromAMapAPojoOrAModelAndView(path: string): Promise<void> {
        const html = await this.httpClient.retrieve(path);
        Assertions.assertTrue(html!.includes("<h1>username: <span>sdelamo</span></h1>"), path);
    }
}
