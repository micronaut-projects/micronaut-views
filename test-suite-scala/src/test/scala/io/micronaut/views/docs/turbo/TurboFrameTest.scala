package io.micronaut.views.docs.turbo

import io.micronaut.context.annotation.Property
import io.micronaut.context.annotation.Requires
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Consumes
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Header
import io.micronaut.http.annotation.Part
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.multipart.MultipartBody
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.views.ModelAndView
import io.micronaut.views.View
import io.micronaut.views.turbo.TurboFrame
import io.micronaut.views.turbo.TurboFrameView
import io.micronaut.views.turbo.TurboStreamView
import io.micronaut.views.turbo.http.TurboHttpHeaders
import io.micronaut.views.turbo.http.TurboMediaType
import jakarta.inject.Inject
import org.jspecify.annotations.Nullable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import java.util
import scala.compiletime.uninitialized
import scala.jdk.CollectionConverters.*

@Property(name = "micronaut.views.soy.enabled", value = StringUtils.FALSE)
@Property(name = "micronaut.security.enabled", value = StringUtils.FALSE)
@Property(name = "spec.name", value = "TurboFrameTest")
@MicronautTest
class TurboFrameTest:

  @Inject
  @Client("/")
  var httpClient: HttpClient = uninitialized

  @Test
  def youCanUseTurboFrameToRenderFrame(): Unit =
    val client = httpClient.toBlocking
    assertEditPage(client.retrieve(HttpRequest.GET[Any]("/frame").accept(MediaType.TEXT_HTML)))
    assertFrameOnly(client.retrieve(HttpRequest.GET[Any]("/frame")
      .accept(MediaType.TEXT_HTML)
      .header(TurboHttpHeaders.TURBO_FRAME, "message_1")))

    assertEditPage(client.retrieve(HttpRequest.GET[Any]("/frame/builder").accept(MediaType.TEXT_HTML)))
    assertFrameOnly(client.retrieve(HttpRequest.GET[Any]("/frame/builder")
      .accept(MediaType.TEXT_HTML)
      .header(TurboHttpHeaders.TURBO_FRAME, "message_1")))

    val body = MultipartBody.builder()
      .addPart("id", "1")
      .addPart("title", "My new title")
      .addPart("body", "My new body")
      .build()
    val html = client.retrieve(
      HttpRequest.POST("/frame/messages/1", body)
        .contentType(MediaType.MULTIPART_FORM_DATA)
        .accept(TurboMediaType.TURBO_STREAM)
        .header(TurboHttpHeaders.TURBO_FRAME, "message_1")
    )
    assertEquals(
      "<turbo-stream action=\"update\" target=\"message_1\"><template><h1>My new title</h1>\n" +
        "<p>My new body</p>\n" +
        "</template></turbo-stream>",
      html
    )

  private def assertEditPage(html: String): Unit =
    assertTrue(html.contains("<h1>Editing message</h1>"))
    assertFrame(html)

  private def assertFrameOnly(html: String): Unit =
    assertFalse(html.contains("<h1>Editing message</h1>"))
    assertFrame(html)

  private def assertFrame(html: String): Unit =
    assertTrue(html.contains("""<turbo-frame id="message_1">"""))
    assertTrue(html.contains("""<form action="/messages/1">"""))

object TurboFrameTest:

  @Requires(property = "spec.name", value = "TurboFrameTest")
  @Controller("/frame")
  class TurboFrameController:

    //tag::turboFrameView[]
    @Produces(Array(MediaType.TEXT_HTML))
    @TurboFrameView("form")
    @View("edit")
    @Get
    def index(): util.Map[String, Any] =
      Map("message" -> Message(1L, "My message title", "My message content")).asJava
    //end::turboFrameView[]

    //tag::turboFramePost[]
    @Consumes(Array(MediaType.MULTIPART_FORM_DATA))
    @TurboStreamView("view")
    @Produces(Array(MediaType.TEXT_HTML, TurboMediaType.TURBO_STREAM))
    @Post("/messages/{id}")
    def processEdit(@Part id: Int, @Part title: String, @Part body: String): util.Map[String, Any] =
      // Process the posted data, and return the updated message
      Map("message" -> Message(id, title, body)).asJava
    //end::turboFramePost[]

    @Produces(Array(MediaType.TEXT_HTML))
    @Get("/builder")
    def index(@Nullable @Header(TurboHttpHeaders.TURBO_FRAME) turboFrame: String | Null): HttpResponse[?] =
      val messageId = 1L
      val model = Map("message" -> Message(messageId, "My message title", "My message content")).asJava
      val body =
        if turboFrame == null then ModelAndView("edit", model)
        else
          TurboFrame.builder()
            .id(s"message_$messageId")
            .templateModel(model)
            .templateView("form")
      HttpResponse.ok(body).contentType(MediaType.TEXT_HTML)
