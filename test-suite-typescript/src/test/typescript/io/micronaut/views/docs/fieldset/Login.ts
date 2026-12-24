import { Introspected } from "java:io.micronaut.core.annotation";
import { InputPassword } from "java:io.micronaut.views.fields.annotations";
import { NotBlank } from "java:jakarta.validation.constraints";

@Introspected
export class Login {
    constructor(
        @NotBlank readonly username: string,
        @InputPassword @NotBlank readonly password: string
    ) {
    }
}
