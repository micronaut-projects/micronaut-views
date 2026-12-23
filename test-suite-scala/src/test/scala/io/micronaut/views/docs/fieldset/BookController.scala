package io.micronaut.views.docs.fieldset

import io.micronaut.context.annotation.Requires
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Consumes
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Error
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.uri.UriBuilder
import io.micronaut.views.ModelAndView
import io.micronaut.views.View
import io.micronaut.views.fields.FormGenerator
import jakarta.validation.ConstraintViolationException
import jakarta.validation.Valid

import java.util
import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*

@Requires(property = "spec.name", value = "BookControllerTest")
//tag::clazz[]
@Controller("/books")
class BookController(formGenerator: FormGenerator, bookRepository: BookRepository):

  import BookController.*

  @Produces(Array(MediaType.TEXT_HTML))
  @View("/books/create.html")
  @Get("/create")
  def create(): util.Map[String, Any] =
    Map(Form -> formGenerator.generate(ControllerPath + SavePath, classOf[BookSave])).asJava

  @Produces(Array(MediaType.TEXT_HTML))
  @View("/books/list.html")
  @Get("/list")
  def list(): util.Map[String, Any] =
    Map("books" -> bookRepository.findAll().asJava).asJava

  @Produces(Array(MediaType.TEXT_HTML))
  @Consumes(Array(MediaType.APPLICATION_FORM_URLENCODED))
  @Post(SavePath)
  def save(@Valid @Body bookSave: BookSave): HttpResponse[?] =
    bookRepository.save(Book(bookSave.title, bookSave.pages))
    HttpResponse.seeOther(UriBuilder.of(ControllerPath).path("list").build())

  @Error(exception = classOf[ConstraintViolationException])
  def onConstraintViolationException(request: HttpRequest[?], ex: ConstraintViolationException): HttpResponse[?] =
    request.getBody(classOf[BookSave]).toScala match
      case Some(bookSave) if request.getPath == ControllerPath + SavePath =>
        val form = formGenerator.generate(ControllerPath + SavePath, bookSave, ex)
        HttpResponse.unprocessableEntity().body(ModelAndView("/books/create.html", Map(Form -> form).asJava))
      case _ => HttpResponse.serverError()

object BookController:
  final val ControllerPath = "/books"
  final val SavePath = "/save"
  final val Form = "form"
//end::clazz[]
