package io.micronaut.views.docs.turbo

import io.micronaut.context.annotation.Property
import io.micronaut.context.annotation.Requires
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Header
import io.micronaut.http.annotation.Produces
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.views.ModelAndView
import io.micronaut.views.turbo.TurboFrame
import io.micronaut.views.turbo.http.TurboHttpHeaders
import jakarta.inject.Inject
import org.jspecify.annotations.Nullable
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import scala.compiletime.uninitialized
import scala.jdk.CollectionConverters.*

@Property(name = "micronaut.views.soy.enabled", value = StringUtils.FALSE)
@Property(name = "micronaut.security.enabled", value = StringUtils.FALSE)
@Property(name = "spec.name", value = "TurboFrameBuilderTest")
@MicronautTest
class TurboFrameBuilderTest:

  @Inject
  @Client("/")
  var httpClient: HttpClient = uninitialized

  @Test
  def youCanUseTurboFrameToRenderFrame(): Unit =
    val client = httpClient.toBlocking
    assertEditPage(client.retrieve(HttpRequest.GET[Any]("/frame/builder").accept(MediaType.TEXT_HTML)))
    assertFrameOnly(client.retrieve(HttpRequest.GET[Any]("/frame/builder")
      .accept(MediaType.TEXT_HTML)
      .header(TurboHttpHeaders.TURBO_FRAME, "message_1")))

  private def assertEditPage(html: String): Unit =
    assertTrue(html.contains("<h1>Editing message</h1>"))
    assertFrame(html)

  private def assertFrameOnly(html: String): Unit =
    assertFalse(html.contains("<h1>Editing message</h1>"))
    assertFrame(html)

  private def assertFrame(html: String): Unit =
    assertTrue(html.contains("""<turbo-frame id="message_1">"""))
    assertTrue(html.contains("""<form action="/messages/1">"""))

object TurboFrameBuilderTest:

  @Requires(property = "spec.name", value = "TurboFrameBuilderTest")
  @Controller("/frame")
  class TurboFrameController:

    //tag::turboFrameBuilder[]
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
    //end::turboFrameBuilder[]
