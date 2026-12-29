import { Property } from "java:io.micronaut.context.annotation";
import { HttpRequest, HttpStatus, MediaType } from "java:io.micronaut.http";
import { HttpClient } from "java:io.micronaut.http.client";
import { Client } from "java:io.micronaut.http.client.annotation";
import { HttpClientResponseException } from "java:io.micronaut.http.client.exceptions";
import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { Inject } from "java:jakarta.inject";
import { String as JavaString } from "java:java.lang";
import { Assertions, Test } from "java:org.junit.jupiter.api";

@Property({ name: "micronaut.views.soy.enabled", value: "false" })
@Property({ name: "micronaut.security.enabled", value: "false" })
@Property({ name: "spec.name", value: "BookControllerTest" })
@MicronautTest
export class BookControllerTest {

    @Inject
    @Client("/")
    private httpClient!: HttpClient;

    @Test
    async theFormIsGeneratedValidatedAndSaved(): Promise<void> {
        let html = await this.get("/books/create");
        this.assertContains(html, '<form action="/books/save" method="post">'
            + '<div class="mb-3">'
            + '<label for="title" class="form-label">Title</label>'
            + '<input type="text" name="title" value="" id="title" minlength="2" maxlength="255" class="form-control" required="required"/>'
            + '</div>'
            + '<div class="mb-3">'
            + '<label for="pages" class="form-label">Pages</label>'
            + '<input type="number" name="pages" value="" id="pages" min="1" max="21450" class="form-control" required="required"/>'
            + '</div>'
            + '<input type="submit" value="Submit" class="btn btn-primary"/>'
            + '</form>');

        html = await this.unprocessable("title=Building Microservices&pages=0");
        this.assertContains(html, '<input type="number" name="pages" value="0" id="pages" min="1" max="21450" class="form-control is-invalid" aria-describedby="pagesValidationServerFeedback" required="required"/>');
        this.assertContains(html, '<div id="pagesValidationServerFeedback" class="invalid-feedback">must be greater than or equal to 1</div>');

        html = await this.get("/books/list");
        Assertions.assertFalse(html.includes("<li>"));

        html = await this.save("title=Building Microservices&pages=120");
        this.assertContains(html, "<li><span>Building Microservices</span><span>120</span></li>");
    }

    private async get(path: string): Promise<string> {
        return (await this.httpClient.retrieve(HttpRequest.GET(path).accept(MediaType.TEXT_HTML)))!;
    }

    private async save(form: string): Promise<string> {
        return (await this.httpClient.retrieve(HttpRequest.POST("/books/save", form)
            .contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .accept(MediaType.TEXT_HTML)))!;
    }

    private async unprocessable(form: string): Promise<string> {
        try {
            await this.save(form);
        } catch (e) {
            if (e instanceof HttpClientResponseException) {
                Assertions.assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, e.getStatus());
                return e.getResponse().getBody(JavaString).get();
            }
            throw e;
        }
        return Assertions.fail("an invalid form is not saved");
    }

    private assertContains(html: string, expected: string): void {
        Assertions.assertTrue(html.includes(expected), html);
    }
}
