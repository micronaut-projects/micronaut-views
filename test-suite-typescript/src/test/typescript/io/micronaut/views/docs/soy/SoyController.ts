import { Requires } from "java:io.micronaut.context.annotation";
import { HttpResponse } from "java:io.micronaut.http";
import { Controller, Get } from "java:io.micronaut.http.annotation";
import { View } from "java:io.micronaut.views";

@Requires({ property: "spec.name", value: "soy" })
//tag::clazz[]
@Controller("/soy")
export class SoyController {

    @View("sample.home")
    @Get
    home(): HttpResponse<any> {
        return HttpResponse.ok({ loggedIn: true, username: "sgammon" });
    }
}
//end::clazz[]
