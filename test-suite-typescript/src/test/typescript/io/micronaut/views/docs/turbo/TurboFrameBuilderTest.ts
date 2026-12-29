import { Property, Requires } from "java:io.micronaut.context.annotation";
import { HttpRequest, HttpResponse, MediaType } from "java:io.micronaut.http";
import { Controller, Get, Header, Produces } from "java:io.micronaut.http.annotation";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { ModelAndView } from "java:io.micronaut.views";
import { TurboFrame } from "java:io.micronaut.views.turbo";
import { TurboHttpHeaders } from "java:io.micronaut.views.turbo.http";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { Message } from "./Message";

@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@Property({ name: "micronaut.security.enabled", value: "false" })
@Property({ name: "spec.name", value: "TurboFrameBuilderTest" })
@MicronautTest
export class TurboFrameBuilderTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Test
    async youCanUseTurboFrameToRenderFrame(): Promise<void> {
        let html = await this.httpClient.retrieve(HttpRequest.GET("/frame/builder").accept(MediaType.TEXT_HTML));
        Assertions.assertTrue(html!.includes("<h1>Editing message</h1>"));
        Assertions.assertTrue(html!.includes('<turbo-frame id="message_1">'));
        Assertions.assertTrue(html!.includes('<form action="/messages/1">'));

        html = await this.httpClient.retrieve(HttpRequest.GET("/frame/builder")
            .accept(MediaType.TEXT_HTML)
            .header(TurboHttpHeaders.TURBO_FRAME, "message_1"));
        Assertions.assertFalse(html!.includes("<h1>Editing message</h1>"));
        Assertions.assertTrue(html!.includes('<turbo-frame id="message_1">'));
        Assertions.assertTrue(html!.includes('<form action="/messages/1">'));
    }
}

@Requires({ property: "spec.name", value: "TurboFrameBuilderTest" })
@Controller("/frame")
export class TurboFrameBuilderController {

    //tag::turboFrameBuilder[]
    @Produces(MediaType.TEXT_HTML)
    @Get("/builder")
    index(@Header(TurboHttpHeaders.TURBO_FRAME) turboFrame: string | null): HttpResponse<any> {
        const messageId = 1;
        const model = {
            message: new Message(messageId, "My message title", "My message content")
        };
        return HttpResponse.ok(turboFrame === null ?
                new ModelAndView("edit", model) :
                TurboFrame.builder()
                    .id(`message_${messageId}`)
                    .templateModel(model)
                    .templateView("form"))
            .contentType(MediaType.TEXT_HTML);
    }
    //end::turboFrameBuilder[]
}
