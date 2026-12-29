import { Introspected } from "java:io.micronaut.core.annotation";
import type { long } from "micronaut";

@Introspected
export class Author {
    constructor(readonly id: long, readonly title: string) {
    }
}
