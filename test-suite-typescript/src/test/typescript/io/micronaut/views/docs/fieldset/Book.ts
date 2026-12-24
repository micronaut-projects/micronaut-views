import { Introspected } from "java:io.micronaut.core.annotation";
import type { int } from "micronaut";

@Introspected
export class Book {
    constructor(readonly title: string, readonly pages: int) {
    }
}
