import { Requires } from "java:io.micronaut.context.annotation";
import { HttpRequest, HttpResponse, MediaType } from "java:io.micronaut.http";
import { Body, Consumes, Controller, Error, Get, Post, Produces } from "java:io.micronaut.http.annotation";
import { UriBuilder } from "java:io.micronaut.http.uri";
import { ModelAndView, View } from "java:io.micronaut.views";
import { FormGenerator } from "java:io.micronaut.views.fields";
import { ConstraintViolationException, Valid } from "java:jakarta.validation";
import { Book } from "./Book";
import { BookRepository } from "./BookRepository";
import { BookSave } from "./BookSave";

//tag::clazz[]
const CONTROLLER_PATH = "/books";
const SAVE_PATH = "/save";

//end::clazz[]
@Requires({ property: "spec.name", value: "BookControllerTest" })
//tag::clazz[]
@Controller(CONTROLLER_PATH)
export class BookController {

    constructor(private readonly formGenerator: FormGenerator,
                private readonly bookRepository: BookRepository) {
    }

    @Produces(MediaType.TEXT_HTML)
    @View("/books/create.html")
    @Get("/create")
    create(): Record<string, any> {
        return { form: this.formGenerator.generate(CONTROLLER_PATH + SAVE_PATH, BookSave) };
    }

    @Produces(MediaType.TEXT_HTML)
    @View("/books/list.html")
    @Get("/list")
    list(): Record<string, any> {
        return { books: this.bookRepository.findAll() };
    }

    @Produces(MediaType.TEXT_HTML)
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Post(SAVE_PATH)
    save(@Valid @Body bookSave: BookSave): HttpResponse<any> {
        this.bookRepository.save(new Book(bookSave.title, bookSave.pages!));
        return HttpResponse.seeOther(UriBuilder.of(CONTROLLER_PATH).path("list").build());
    }

    @Error({ exception: ConstraintViolationException })
    onConstraintViolationException(request: HttpRequest<any>, ex: ConstraintViolationException): HttpResponse<any> {
        if (request.getPath() === CONTROLLER_PATH + SAVE_PATH) {
            const bookSave = request.getBody(BookSave).orElse(null);
            if (bookSave) {
                const form = this.formGenerator.generate(CONTROLLER_PATH + SAVE_PATH, bookSave, ex);
                return HttpResponse.unprocessableEntity().body(new ModelAndView("/books/create.html", { form }));
            }
        }
        return HttpResponse.serverError();
    }
}
//end::clazz[]
