import { Singleton } from "java:jakarta.inject";
import { Author } from "./Author";

@Singleton
export class AuthorRepository {

    findAll(): Author[] {
        return [
            new Author(1, "Kishori Sharan"),
            new Author(2, "Peter Späth"),
            new Author(3, "Sam Newman")
        ];
    }
}
