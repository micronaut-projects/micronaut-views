import { Requires } from "java:io.micronaut.context.annotation";
import { Controller, Get } from "java:io.micronaut.http.annotation";
import { Secured } from "java:io.micronaut.security.annotation";
import { SecurityRule } from "java:io.micronaut.security.rules";
import { ModelAndView, View } from "java:io.micronaut.views";
import { Fruit } from "./Fruit";

@Secured(SecurityRule.IS_ANONYMOUS)
@Requires({ property: "spec.name", value: "ModelAndViewSpec" })
@Controller
export class FruitsController {

    //tag::pojo[]
    @View("fruits")
    @Get
    index(): Fruit {
        return new Fruit("apple", "red");
    }
    //end::pojo[]

    @View("fruits")
    @Get("/null")
    nullModel(): Fruit | null {
        return null;
    }

    @View("fruits")
    @Get("/map")
    collectionModel(): Record<string, any> {
        return { fruit: new Fruit("orange", "orange") };
    }

    @Get("/processor")
    processor(): ModelAndView<Record<string, any>> {
        return new ModelAndView("fruits-processor", { fruit: new Fruit("orange", "orange") });
    }
}
