import { Serdeable } from "java:io.micronaut.serde.annotation";
import { InputHidden, Select } from "java:io.micronaut.views.fields.annotations";
import { NotNull } from "java:jakarta.validation.constraints";
import type { long } from "micronaut";
import { AuthorFetcher } from "./AuthorFetcher";

//tag::clazz[]
@Serdeable
export class BookAuthorSave {
    constructor(
        @NotNull @InputHidden readonly bookId: long | null,
        @NotNull @Select({ fetcher: AuthorFetcher }) readonly authorId: long | null
    ) {
    }
}
//end::clazz[]
