package io.micronaut.views.docs.fieldset

import io.micronaut.context.annotation.Requires
import jakarta.inject.Singleton

import java.util.concurrent.CopyOnWriteArrayList
import scala.jdk.CollectionConverters.*

@Requires(property = "spec.name", value = "BookControllerTest")
@Singleton
class BookRepository:

  private val books = CopyOnWriteArrayList[Book]()

  def findAll(): List[Book] = books.asScala.toList

  def save(book: Book): Book =
    books.add(book)
    book
