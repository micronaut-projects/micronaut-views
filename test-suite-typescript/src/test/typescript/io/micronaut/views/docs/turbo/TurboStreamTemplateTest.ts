import { Property } from "java:io.micronaut.context.annotation";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { TurboStream, TurboStreamAction, TurboStreamRenderer } from "java:io.micronaut.views.turbo";
import { Inject } from "java:jakarta.inject";
import { StringWriter } from "java:java.io";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { Fruit } from "./Fruit";

@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@MicronautTest({ startApplication: false })
export class TurboStreamTemplateTest {

    @Inject
    private turboStreamRenderer!: TurboStreamRenderer;

    @Test
    turboRendererAllowsYouToRenderTemplates(): void {
        const turboStreamRenderer = this.turboStreamRenderer;
        //tag::turbostreamrenderer[]
        const view = "fruit";
        const model = { fruit: new Fruit("Banana", "Yellow") };
        const builder = TurboStream.builder()
            .action(TurboStreamAction.APPEND)
            .targetDomId("dom_id")
            .template(view, model);
        const writable = turboStreamRenderer.render(builder, null);
        //end::turbostreamrenderer[]
        Assertions.assertTrue(writable.isPresent());
        const writer = new StringWriter();
        writable.get().writeTo(writer);

        Assertions.assertEquals('<turbo-stream action="append" target="dom_id">'
            + "<template>"
            + "<h1>fruit: Banana</h1>\n"
            + "<h2>color: Yellow</h2>\n"
            + "</template>"
            + "</turbo-stream>", writer.toString());
    }
}
