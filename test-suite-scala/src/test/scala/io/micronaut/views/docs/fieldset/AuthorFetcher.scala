package io.micronaut.views.docs.fieldset

import io.micronaut.views.fields.elements.Option
import io.micronaut.views.fields.fetchers.OptionFetcher
import io.micronaut.views.fields.messages.Message
import jakarta.inject.Singleton

import java.util
import scala.jdk.CollectionConverters.*

//tag::clazz[]
@Singleton
class AuthorFetcher(authorRepository: AuthorRepository) extends OptionFetcher[Long]:

  override def generate(fieldType: Class[Long]): util.List[Option] =
    authorRepository.findAll().map(option(_)).asJava

  override def generate(instance: Long): util.List[Option] =
    authorRepository.findAll().map(author => option(author, author.id == instance)).asJava

  private def option(author: Author, selected: Boolean = false): Option =
    Option.builder()
      .selected(selected)
      .value(author.id.toString)
      .label(Message.of(author.title))
      .build()
//end::clazz[]
