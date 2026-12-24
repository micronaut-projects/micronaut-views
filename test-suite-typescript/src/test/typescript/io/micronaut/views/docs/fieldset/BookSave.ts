import { Serdeable } from "java:io.micronaut.serde.annotation";
import { Max, Min, NotBlank, NotNull, Size } from "java:jakarta.validation.constraints";
import type { int } from "micronaut";

@Serdeable
export class BookSave {
    constructor(
        @Size({ min: 2, max: 255 }) @NotBlank readonly title: string,
        @Min(1) @Max(21450) @NotNull readonly pages: int | null
    ) {
    }
}
