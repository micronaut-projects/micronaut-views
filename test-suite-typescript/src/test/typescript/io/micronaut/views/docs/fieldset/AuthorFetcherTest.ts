import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Form, FormGenerator } from "java:io.micronaut.views.fields";
import { InputHiddenFormElement, SelectFormElement } from "java:io.micronaut.views.fields.elements";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { BookAuthorSave } from "./BookAuthorSave";

@MicronautTest({ startApplication: false })
export class AuthorFetcherTest {

    @Inject
    private formGenerator!: FormGenerator;

    @Test
    theOptionsOfTheSelectAreLoadedWithTheFetcher(): void {
        const form = this.formGenerator.generate("/books/authors/save", BookAuthorSave);
        Assertions.assertEquals("/books/authors/save", form.action());
        const bookId = form.fieldset().fields().get(0) as InputHiddenFormElement;
        Assertions.assertInstanceOf(InputHiddenFormElement, bookId);
        Assertions.assertEquals("bookId", bookId.name());
        const authorId = this.authorId(form);
        Assertions.assertEquals("authorId", authorId.name());
        const options = Array.from(authorId.options()!);
        Assertions.assertEquals("1,2,3", options.map(option => option.value()).join());
        Assertions.assertEquals("Kishori Sharan,Peter Späth,Sam Newman", options.map(option => option.label().defaultMessage()).join());
        Assertions.assertFalse(options.some(option => option.selected()));
    }

    @Test
    theOptionOfTheInstanceIsSelected(): void {
        const form = this.formGenerator.generate("/books/authors/save", new BookAuthorSave(1, 3));
        Assertions.assertEquals("false,false,true",
            Array.from(this.authorId(form).options()!, option => option.selected()).join());
    }

    private authorId(form: Form): SelectFormElement {
        const authorId = form.fieldset().fields().get(1);
        Assertions.assertInstanceOf(SelectFormElement, authorId);
        return authorId as SelectFormElement;
    }
}
