import { Requires } from "java:io.micronaut.context.annotation";
import { ApplicationConfiguration } from "java:io.micronaut.runtime";
import { ModelAndView } from "java:io.micronaut.views";
import { ViewModelProcessor } from "java:io.micronaut.views.model";
import { Singleton } from "java:jakarta.inject";
import { Map } from "java:java.util";

@Requires({ property: "spec.name", value: "ModelAndViewSpec" })
//tag::class[]
@Singleton // <1>
export class ConfigViewModelProcessor implements ViewModelProcessor<Map<string, any>, any> {

    constructor(private readonly config: ApplicationConfiguration) {
    }

    process(request: any, modelAndView: ModelAndView<Map<string, any>>): void {
        modelAndView.getModel().ifPresent(model =>
            this.config.getName().ifPresent(name => {
                model.put("applicationName", name);
            }));
    }
}
//end::class[]
