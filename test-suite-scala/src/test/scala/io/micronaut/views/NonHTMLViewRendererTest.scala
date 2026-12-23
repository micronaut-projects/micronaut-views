package io.micronaut.views

import io.micronaut.context.annotation.Property
import io.micronaut.context.annotation.Requires
import io.micronaut.core.io.Writable
import io.micronaut.core.order.Ordered
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpRequest
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Produces
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.serde.annotation.Serdeable
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.jspecify.annotations.Nullable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import java.util
import scala.beans.BeanProperty
import scala.compiletime.uninitialized
import scala.jdk.CollectionConverters.*

@Property(name = "spec.name", value = "CsvViewRendererSpec")
@Property(name = "micronaut.views.soy.enabled", value = StringUtils.FALSE)
@Property(name = "micronaut.security.enabled", value = StringUtils.FALSE)
@MicronautTest
class NonHTMLViewRendererTest:

  @Inject
  @Client("/")
  var httpClient: HttpClient = uninitialized

  @Test
  def testADefaultHTMLViewsRendererEGVelocityIsPickedIfNotTypedRenderedForMediaTypeIsFound(): Unit =
    assertTrue(books(MediaType.TEXT_HTML).contains("<h2>#books: 3</h2>"))

  @Test
  def ifNoViewResolvedItRendersAsJson(): Unit =
    val json = books(MediaType.APPLICATION_JSON)

    assertTrue(json.startsWith("""{"books":"""))
    assertTrue(json.contains("""{"isbn":"1491950358","name":"Building Microservices"}"""))
    assertTrue(json.contains("""{"isbn":"1680502395","name":"Release It!"}"""))
    assertTrue(json.contains("""{"isbn":"0321601912","name":"Continuous Delivery"}"""))

  @Test
  def youCanRegisterViewsRendererForMediaTypesOtherThanHTML(): Unit =
    assertEquals(
      """1491950358,Building Microservices
        |1680502395,Release It!
        |0321601912,Continuous Delivery""".stripMargin,
      books(MediaType.TEXT_CSV)
    )
    assertEquals(
      """<books>
        |<book><isbn>1491950358</isbn><name>Building Microservices</name></book>
        |<book><isbn>1680502395</isbn><name>Release It!</name></book>
        |<book><isbn>0321601912</isbn><name>Continuous Delivery</name></book>
        |</books>""".stripMargin,
      books(MediaType.TEXT_XML)
    )

  private def books(mediaType: String): String =
    httpClient.toBlocking.retrieve(HttpRequest.GET[Any]("/books").accept(mediaType))

object NonHTMLViewRendererTest:

  @Produces(Array(MediaType.TEXT_XML))
  @Requires(property = "spec.name", value = "CsvViewRendererSpec")
  @Singleton
  class XmlViewRenderer extends ViewsRenderer[Library, HttpRequest[?]]:

    override def render(viewName: String, @Nullable data: Library, @Nullable request: HttpRequest[?]): Writable =
      out =>
        val books = data.books.asScala.map(b => s"<book><isbn>${b.isbn}</isbn><name>${b.name}</name></book>")
        out.write(books.mkString("<books>\n", "\n", "\n</books>"))

    override def exists(viewName: String): Boolean = "books".equalsIgnoreCase(viewName)

  @Produces(Array(MediaType.TEXT_CSV))
  @Requires(property = "spec.name", value = "CsvViewRendererSpec")
  @Singleton
  class SingleBookViewRenderer extends ViewsRenderer[Book, HttpRequest[?]]:

    // this renderer should not be used because it specifies a different type
    override def render(viewName: String, @Nullable data: Book, @Nullable request: HttpRequest[?]): Writable =
      out => out.write("FAIL")

    override def exists(viewName: String): Boolean = true

    override def getOrder: Int = Ordered.HIGHEST_PRECEDENCE

  @Produces(Array(MediaType.TEXT_CSV))
  @Requires(property = "spec.name", value = "CsvViewRendererSpec")
  @Singleton
  class CsvViewRenderer extends ViewsRenderer[Library, HttpRequest[?]]:

    override def render(viewName: String, @Nullable data: Library, @Nullable request: HttpRequest[?]): Writable =
      out => out.write(data.books.asScala.map(b => s"${b.isbn},${b.name}").mkString("\n"))

    override def exists(viewName: String): Boolean = "books".equalsIgnoreCase(viewName)

  @Serdeable
  case class Book(isbn: String, name: String)

  @Serdeable
  case class Library(books: util.List[Book])

  @Requires(property = "spec.name", value = "CsvViewRendererSpec")
  @Controller("/books")
  class BooksController:

    private val books = Library(util.List.of(
      Book("1491950358", "Building Microservices"),
      Book("1680502395", "Release It!"),
      Book("0321601912", "Continuous Delivery")
    ))

    @View("books")
    @Get(produces = Array(MediaType.TEXT_CSV))
    def index(): Library = books

    @Produces(Array(MediaType.TEXT_HTML))
    @View("books")
    @Get
    def booksHtml(): Library = books

    @Get
    def json(): Library = books

    @View("books")
    @Get(produces = Array(MediaType.TEXT_XML))
    def booksXml(): Library = books
