import { MicronautTest } from "java:io.micronaut.test.extensions.junit5.annotation";
import { FormGenerator } from "java:io.micronaut.views.fields";
import { InputPasswordFormElement, InputTextFormElement } from "java:io.micronaut.views.fields.elements";
import { Inject } from "java:jakarta.inject";
import { Assertions, Test } from "java:org.junit.jupiter.api";
import { Login } from "./Login";

@MicronautTest({ startApplication: false })
export class LoginFormTest {

    @Inject
    private formGenerator!: FormGenerator;

    @Test
    thePasswordFieldIsRenderedAsAPasswordInput(): void {
        const form = this.formGenerator.generate("/login", Login);
        Assertions.assertEquals("/login", form.action());
        Assertions.assertEquals("post", form.method());
        const fields = form.fieldset().fields();
        Assertions.assertEquals(3, fields.size());
        const username = fields.get(0) as InputTextFormElement;
        Assertions.assertInstanceOf(InputTextFormElement, username);
        Assertions.assertEquals("username", username.name());
        Assertions.assertTrue(username.required());
        const password = fields.get(1) as InputPasswordFormElement;
        Assertions.assertInstanceOf(InputPasswordFormElement, password);
        Assertions.assertEquals("password", password.name());
        Assertions.assertTrue(password.required());
    }
}
