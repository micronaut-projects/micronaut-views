import { SoyFileSet } from "java:com.google.template.soy";
import { Requires } from "java:io.micronaut.context.annotation";
import { ResourceLoader } from "java:io.micronaut.core.io";
import { ViewsConfiguration } from "java:io.micronaut.views";
import { SoyFileSetProvider } from "java:io.micronaut.views.soy";
import { Singleton } from "java:jakarta.inject";
import { File } from "java:java.io";

@Requires({ property: "spec.name", value: "soy" })
//tag::clazz[]
@Singleton
export class CustomSoyFileSetProvider implements SoyFileSetProvider.Required {
    private static readonly VIEWS = ["home.soy"];

    private readonly folder: string;

    constructor(viewsConfiguration: ViewsConfiguration, private readonly resourceLoader: ResourceLoader) {
        this.folder = viewsConfiguration.getFolder();
    }

    provideSoyFileSet(): SoyFileSet {
        const builder = SoyFileSet.builder();
        for (const template of CustomSoyFileSetProvider.VIEWS) {
            this.resourceLoader.getResource(`${this.folder}/${template}`).ifPresent(url => {
                try {
                    builder.add(new File(url.toURI()));
                } catch (e) {
                    console.warn(`Exception raised while generating the SoyFileSet for folder ${this.folder}`, e);
                }
            });
        }
        return builder.build();
    }
}
//end::clazz[]
