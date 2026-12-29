package io.micronaut.views.docs.fieldset

import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.views.fields.FormGenerator
import io.micronaut.views.fields.elements.InputHiddenFormElement
import io.micronaut.views.fields.elements.SelectFormElement
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

import scala.compiletime.uninitialized
import scala.jdk.CollectionConverters.*

@MicronautTest(startApplication = false)
class AuthorFetcherTest:

  @Inject
  var formGenerator: FormGenerator = uninitialized

  @Test
  def theOptionsOfTheSelectAreLoadedWithTheFetcher(): Unit =
    var form = formGenerator.generate("/books/authors/save", classOf[BookAuthorSave])

    assertEquals("/books/authors/save", form.action())
    val bookId = assertInstanceOf(classOf[InputHiddenFormElement], form.fieldset().fields().get(0))
    assertEquals("bookId", bookId.name())
    var authorId = assertInstanceOf(classOf[SelectFormElement], form.fieldset().fields().get(1))
    assertEquals("authorId", authorId.name())
    val options = authorId.options().asScala.toList
    assertEquals(List("1", "2", "3"), options.map(_.value()))
    assertEquals(List("Kishori Sharan", "Peter Späth", "Sam Newman"), options.map(_.label().defaultMessage()))
    assertFalse(options.exists(_.selected()))

    form = formGenerator.generate("/books/authors/save", BookAuthorSave(1L, 3L))
    authorId = assertInstanceOf(classOf[SelectFormElement], form.fieldset().fields().get(1))
    assertEquals(List(false, false, true), authorId.options().asScala.toList.map(_.selected()))
