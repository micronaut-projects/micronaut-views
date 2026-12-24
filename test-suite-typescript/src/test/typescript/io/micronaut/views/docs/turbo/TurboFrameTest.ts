import { Property, Requires } from "java:io.micronaut.context.annotation";
import { HttpRequest, MediaType } from "java:io.micronaut.http";
import { Consumes, Controller, Get, Part, Post, Produces } from "java:io.micronaut.http.annotation";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MultipartBody } from "java:io.micronaut.http.client.multipart";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { View } from "java:io.micronaut.views";
import { TurboFrameView, TurboStreamView } from "java:io.micronaut.views.turbo";
import { TurboHttpHeaders, TurboMediaType } from "java:io.micronaut.views.turbo.http";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import type { int } from "micronaut";
import { Message } from "./Message";

@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@Property({ name: "micronaut.security.enabled", value: "false" })
@Property({ name: "spec.name", value: "TurboFrameTest" })
@MicronautTest
export class TurboFrameTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Test
    async youCanUseTurboFrameToRenderFrame(): Promise<void> {
        let html = await this.httpClient.retrieve(HttpRequest.GET("/frame").accept(MediaType.TEXT_HTML));
        Assertions.assertTrue(html!.includes("<h1>Editing message</h1>"));
        Assertions.assertTrue(html!.includes('<turbo-frame id="message_1">'));
        Assertions.assertTrue(html!.includes('<form action="/messages/1">'));

        html = await this.httpClient.retrieve(HttpRequest.GET("/frame")
            .accept(MediaType.TEXT_HTML)
            .header(TurboHttpHeaders.TURBO_FRAME, "message_1"));
        Assertions.assertFalse(html!.includes("<h1>Editing message</h1>"));
        Assertions.assertTrue(html!.includes('<turbo-frame id="message_1">'));
        Assertions.assertTrue(html!.includes('<form action="/messages/1">'));
    }

    @Test
    async aMultipartFormPostIsAnsweredWithATurboStream(): Promise<void> {
        const body = MultipartBody.builder()
            .addPart("id", "1")
            .addPart("title", "My new <title>")
            .addPart("body", "My new body & more")
            .build();
        const html = await this.httpClient.retrieve(HttpRequest.POST("/frame/messages/1", body)
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .accept(TurboMediaType.TURBO_STREAM));
        Assertions.assertEquals('<turbo-stream action="update"><template><h1>My new &lt;title&gt;</h1>\n'
            + "<p>My new body &amp; more</p>\n"
            + "</template></turbo-stream>", html);
    }
}

@Requires({ property: "spec.name", value: "TurboFrameTest" })
@Controller("/frame")
export class TurboFrameController {

    //tag::turboFrameView[]
    @Produces(MediaType.TEXT_HTML)
    @TurboFrameView("form")
    @View("edit")
    @Get
    index(): Record<string, any> {
        return { message: new Message(1, "My message title", "My message content") };
    }
    //end::turboFrameView[]

    //tag::turboFramePost[]
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @TurboStreamView("view")
    @Produces([MediaType.TEXT_HTML, TurboMediaType.TURBO_STREAM])
    @Post("/messages/{id}")
    processEdit(@Part id: int, @Part title: string, @Part body: string): Record<string, any> {
        // Process the posted data, and return the updated message
        return { message: new Message(id, title, body) };
    }
    //end::turboFramePost[]
}
