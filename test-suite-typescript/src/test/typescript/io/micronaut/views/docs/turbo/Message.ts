import { Introspected } from "java:io.micronaut.core.annotation";
import type { long } from "micronaut";

@Introspected
export class Message {
    constructor(readonly id: long, readonly name: string, readonly content: string) {
    }
}
