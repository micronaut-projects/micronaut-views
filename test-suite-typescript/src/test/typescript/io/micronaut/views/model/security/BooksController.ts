import { Requires } from "java:io.micronaut.context.annotation";
import { Controller, Get } from "java:io.micronaut.http.annotation";
import { Secured } from "java:io.micronaut.security.annotation";
import { SecurityRule } from "java:io.micronaut.security.rules";
import { View } from "java:io.micronaut.views";

@Requires({ property: "spec.name", value: "SecurityViewModelProcessorSpec" })
//tag::class[]
@Controller("/")
export class BooksController {

    @Secured(SecurityRule.IS_AUTHENTICATED)
    @View("securitydecorator")
    @Get
    index(): Record<string, any> {
        return { books: ["Developing Microservices"] };
    }
}
//end::class[]
