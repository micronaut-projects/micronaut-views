import { Property, Requires } from "java:io.micronaut.context.annotation";
import { HttpRequest, HttpResponse } from "java:io.micronaut.http";
import { Controller, Get, Post } from "java:io.micronaut.http.annotation";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { ModelAndView } from "java:io.micronaut.views";
import { HtmxRequestHeaders, HtmxResponse, HtmxResponseHeaders } from "java:io.micronaut.views.htmx.http";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { Fruit } from "../turbo/Fruit";

@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@Property({ name: "micronaut.security.enabled", value: "false" })
@Property({ name: "spec.name", value: "HtmxRequestHeadersTest" })
@MicronautTest
export class HtmxTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Test
    async testHtmxRequestHeaders(): Promise<void> {
        let html = await this.httpClient.retrieve(HttpRequest.GET("/fruits/htmx").header("HX-Request", "true"));
        Assertions.assertEquals("<h1>fruit: Apple</h1>\n<h2>color: Red</h2>\n", html);
        html = await this.httpClient.retrieve(HttpRequest.GET("/fruits/htmx"));
        Assertions.assertTrue(html!.includes("<!DOCTYPE html>"));
    }

    @Test
    async testOutOfBandSwaps(): Promise<void> {
        const html = await this.httpClient.retrieve(HttpRequest.POST("/fruits/htmx", {}).header("HX-Request", "true"));
        Assertions.assertEquals("<h1>fruit: Apple</h1>\n<h2>color: Red</h2>\n"
            + '<div id="message" hx-swap-oob="true">Swap me directly!</div>', html);
    }

    @Test
    async htmxResponseHeaders(): Promise<void> {
        const response = (await this.httpClient.exchange(HttpRequest.GET("/fruits/htmx/responseHeaders").header("HX-Request", "true")))!;
        Assertions.assertEquals("true", response.getHeaders().get("HX-Refresh"));
    }
}

@Requires({ property: "spec.name", value: "HtmxRequestHeadersTest" })
@Controller("/fruits/htmx")
export class HtmxRequestHeadersController {

    //tag::htmxRequestHeaders[]
    @Get
    index(htmxRequestHeaders: HtmxRequestHeaders | null): ModelAndView<Record<string, any>> {
        const model = { fruit: new Fruit("Apple", "Red") };
        if (htmxRequestHeaders !== null) {
            return new ModelAndView("fruit", model);
        }
        return new ModelAndView("fruits", model);
    }
    //end::htmxRequestHeaders[]

    //tag::outOfBandSwaps[]
    @Post
    outOfBandSwaps(htmxRequestHeaders: HtmxRequestHeaders): HtmxResponse<any> {
        return HtmxResponse.builder()
            .modelAndView(new ModelAndView("fruit", { fruit: new Fruit("Apple", "Red") }))
            .modelAndView(new ModelAndView("swap", {}))
            .build();
    }
    //end::outOfBandSwaps[]

    //tag::htmxResponseHeaders[]
    @Get("/responseHeaders")
    htmxResponseHeaders(htmxRequestHeaders: HtmxRequestHeaders): HttpResponse<any> {
        return HttpResponse.ok().header(HtmxResponseHeaders.HX_REFRESH, "true");
    }
    //end::htmxResponseHeaders[]
}
