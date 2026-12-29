import { Requires } from "java:io.micronaut.context.annotation";
import { Controller, Get } from "java:io.micronaut.http.annotation";
import { View } from "java:io.micronaut.views";

@Requires({ property: "spec.name", value: "soy" })
@Controller("/soy/renaming")
export class SoyRenamingController {

    @View("sample.renaming")
    @Get
    renaming(): Record<string, any> {
        return {};
    }
}
