import { Property, Requires } from "java:io.micronaut.context.annotation";
import { HttpRequest, MediaType } from "java:io.micronaut.http";
import { Controller, Get, Produces } from "java:io.micronaut.http.annotation";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { TurboStreamAction, TurboStreamView } from "java:io.micronaut.views.turbo";
import { TurboHttpHeaders, TurboMediaType } from "java:io.micronaut.views.turbo.http";
import { Inject } from "java:jakarta.inject";
import { String as JavaString } from "java:java.lang";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { Fruit } from "./Fruit";

@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@Property({ name: "micronaut.security.enabled", value: "false" })
@Property({ name: "spec.name", value: "TurboViewTest" })
@MicronautTest
export class TurboStreamViewTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Test
    async turboView(): Promise<void> {
        //tag::turboviewrequest[]
        const request = HttpRequest.GET("/turbofruit")
            .accept(TurboMediaType.TURBO_STREAM, MediaType.TEXT_HTML, MediaType.APPLICATION_XHTML)
            .header(TurboHttpHeaders.TURBO_FRAME, "dom_id");
        //end::turboviewrequest[]

        const response = (await this.httpClient.exchange(request, JavaString))!;

        Assertions.assertEquals(TurboMediaType.TURBO_STREAM, response.getContentType().get().toString());
        Assertions.assertEquals(
            //tag::turboviewresponse[]
            '<turbo-stream action="append" target="dom_id">' +
                "<template>" +
                    "<h1>fruit: Banana</h1>\n" +
                    "<h2>color: Yellow</h2>\n" +
                "</template>" +
            "</turbo-stream>"
            //end::turboviewresponse[]
            , response.body());
    }
}

@Requires({ property: "spec.name", value: "TurboViewTest" })
@Controller
export class FruitController {

    //tag::turboview[]
    @Produces([MediaType.TEXT_HTML, TurboMediaType.TURBO_STREAM])
    @TurboStreamView({ value: "fruit", action: TurboStreamAction.APPEND })
    @Get("/turbofruit")
    show(): Record<string, any> {
        return { fruit: new Fruit("Banana", "Yellow") };
    }
    //end::turboview[]
}
