import { Serdeable } from "java:io.micronaut.serde.annotation";

@Serdeable
export class Fruit {
    constructor(readonly name: string, readonly color: string) {
    }
}
