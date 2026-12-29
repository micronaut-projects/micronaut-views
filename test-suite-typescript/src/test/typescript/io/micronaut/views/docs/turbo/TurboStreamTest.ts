import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { TurboStream, TurboStreamAction } from "java:io.micronaut.views.turbo";
import { StringWriter } from "java:java.io";
import { Assertions, Test } from "java:org.junit.jupiter.api";

@MicronautTest({ startApplication: false })
export class TurboStreamTest {

    @Test
    turboStreamFluidApi(): void {
        //tag::turbofluidapi[]
        const turboStream = TurboStream.builder()
            .action(TurboStreamAction.APPEND)
            .targetDomId("dom_id")
            .template("Content to append to container designated with the dom_id.")
            .build();
        const writable = turboStream.render();
        //end::turbofluidapi[]

        Assertions.assertTrue(writable.isPresent());
        const writer = new StringWriter();
        writable.get().writeTo(writer);

        Assertions.assertEquals(
            //tag::turbofluidapiresult[]
            '<turbo-stream action="append" target="dom_id">' +
                "<template>" +
                    "Content to append to container designated with the dom_id." +
                "</template>" +
            "</turbo-stream>"
            //end::turbofluidapiresult[]
            , writer.toString());
    }
}
