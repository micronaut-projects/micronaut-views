import { Requires } from "java:io.micronaut.context.annotation";
import { OneObject } from "java:io.micronaut.context.typescript";
import { Singleton } from "java:jakarta.inject";
import { Book } from "./Book";

@Requires({ property: "spec.name", value: "BookControllerTest" })
@Singleton
@OneObject
export class BookRepository {

    private readonly books: Book[] = [];

    findAll(): Book[] {
        return this.books;
    }

    save(book: Book): Book {
        this.books.push(book);
        return book;
    }
}
