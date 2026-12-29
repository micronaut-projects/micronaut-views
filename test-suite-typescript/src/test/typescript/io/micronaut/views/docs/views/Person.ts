import { Introspected } from "java:io.micronaut.core.annotation";

@Introspected
export class Person {
    constructor(readonly username: string, readonly loggedIn: boolean) {
    }
}
