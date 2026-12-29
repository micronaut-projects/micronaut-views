import { Requires } from "java:io.micronaut.context.annotation";
import { HttpResponse } from "java:io.micronaut.http";
import { Controller, Get } from "java:io.micronaut.http.annotation";
import { ModelAndView, View } from "java:io.micronaut.views";
import { Person } from "./Person";

@Requires({ property: "spec.name", value: "ViewsControllerTest" })
//tag::clazz[]
@Controller("/views")
export class ViewsController {
//end::clazz[]

    //tag::map[]
    @View("home") // <1>
    @Get
    index(): HttpResponse<any> {
        return HttpResponse.ok({ loggedIn: true, username: "sdelamo" });
    }
    //end::map[]

    //tag::pojo[]
    @View("home") // <1>
    @Get("/pojo")
    pojo(): HttpResponse<Person> {
        return HttpResponse.ok(new Person("sdelamo", true));
    }
    //end::pojo[]

    //tag::modelAndView[]
    @Get("/modelAndView")
    modelAndView(): ModelAndView<Person> {
        return new ModelAndView("home", new Person("sdelamo", true));
    }
    //end::modelAndView[]
//tag::endclass[]
}
//end::endclass[]
