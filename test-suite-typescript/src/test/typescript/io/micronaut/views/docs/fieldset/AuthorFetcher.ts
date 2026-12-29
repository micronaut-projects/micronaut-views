import { Option } from "java:io.micronaut.views.fields.elements";
import { OptionFetcher } from "java:io.micronaut.views.fields.fetchers";
import { Message } from "java:io.micronaut.views.fields.messages";
import { Singleton } from "java:jakarta.inject";
import { List } from "java:java.util";
import type { JavaClass, JavaList, long } from "micronaut";
import { AuthorRepository } from "./AuthorRepository";

//tag::clazz[]
@Singleton
export class AuthorFetcher implements OptionFetcher<long> {

    constructor(private readonly authorRepository: AuthorRepository) {
    }

    generate(type: JavaClass<long>): JavaList<Option>;
    generate(instance: long): JavaList<Option>;
    generate(typeOrInstance: JavaClass<long> | long): JavaList<Option> {
        return List.of(...this.authorRepository.findAll().map(author => Option.builder()
            .selected(author.id === typeOrInstance)
            .value(String(author.id))
            .label(Message.of(author.title))
            .build()));
    }
}
//end::clazz[]
