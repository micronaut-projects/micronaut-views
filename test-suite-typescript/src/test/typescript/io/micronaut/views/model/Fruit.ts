import { Introspected } from "java:io.micronaut.core.annotation";

@Introspected
export class Fruit {
    constructor(readonly name: string, readonly color: string) {
    }
}
