import { Requires } from "java:io.micronaut.context.annotation";
import { ResourceLoader } from "java:io.micronaut.core.io";
import { SoyNamingMapProvider } from "java:io.micronaut.views.soy";
import { Singleton } from "java:jakarta.inject";

@Requires({ property: "spec.name", value: "soy" })
//tag::clazz[]
@Singleton
export class RewriteMapProvider implements SoyNamingMapProvider.Required {
    /** Filename for the JSON class renaming map. */
    private static readonly RENAMING_MAP_NAME = "renaming-map.json";

    private readonly renamingMap: Record<string, string>;

    constructor(resourceLoader: ResourceLoader) {
        // load the renaming map embedded as a resource
        const json = resourceLoader.getResourceAsStream(RewriteMapProvider.RENAMING_MAP_NAME).orElse(null);
        try {
            this.renamingMap = json ? JSON.parse(new TextDecoder().decode(Uint8Array.from(json.readAllBytes()))) : {};
        } finally {
            json?.close();
        }
    }

    /**
     * Provide a CSS renaming map to Soy/Micronaut.
     *
     * @returns Inflated Soy CSS renaming map.
     */
    cssRenamingMap(): (className: string) => string | null {
        // (or whatever logic you need to rewrite the class)
        return className => this.renamingMap[className] ?? null;
    }
}
//end::clazz[]
