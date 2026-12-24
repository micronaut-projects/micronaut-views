package io.micronaut.views.docs.fieldset

import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.views.fields.FormGenerator
import io.micronaut.views.fields.elements.InputPasswordFormElement
import io.micronaut.views.fields.elements.InputTextFormElement
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

import scala.compiletime.uninitialized

@MicronautTest(startApplication = false)
class LoginFormTest:

  @Inject
  var formGenerator: FormGenerator = uninitialized

  @Test
  def thePasswordFieldIsRenderedAsAPasswordInput(): Unit =
    val form = formGenerator.generate("/login", classOf[Login])

    assertEquals("/login", form.action())
    assertEquals("post", form.method())
    assertEquals(3, form.fieldset().fields().size())
    val username = assertInstanceOf(classOf[InputTextFormElement], form.fieldset().fields().get(0))
    assertEquals("username", username.name())
    assertEquals(true, username.required())
    val password = assertInstanceOf(classOf[InputPasswordFormElement], form.fieldset().fields().get(1))
    assertEquals("password", password.name())
    assertEquals(true, password.required())
