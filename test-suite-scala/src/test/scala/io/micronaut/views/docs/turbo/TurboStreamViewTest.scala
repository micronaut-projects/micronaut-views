package io.micronaut.views.docs.turbo

import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.Requires
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Produces
import io.micronaut.http.client.HttpClient
import io.micronaut.runtime.server.EmbeddedServer
import io.micronaut.views.turbo.TurboStreamAction
import io.micronaut.views.turbo.TurboStreamView
import io.micronaut.views.turbo.http.TurboHttpHeaders
import io.micronaut.views.turbo.http.TurboMediaType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import java.util
import scala.jdk.CollectionConverters.*
import scala.util.Using

class TurboStreamViewTest:

  @Test
  def turboView(): Unit =
    val configuration = Map[String, AnyRef](
      "micronaut.views.soy.enabled" -> StringUtils.FALSE,
      "spec.name" -> "TurboViewTest",
      "micronaut.security.enabled" -> StringUtils.FALSE
    )
    Using.Manager { use =>
      val embeddedServer = use(ApplicationContext.run(classOf[EmbeddedServer], configuration.asJava))
      val httpClient = use(HttpClient.create(embeddedServer.getURL))

      //tag::turboviewrequest[]
      val request = HttpRequest.GET[Any]("/turbofruit")
        .accept(TurboMediaType.TURBO_STREAM, MediaType.TEXT_HTML, MediaType.APPLICATION_XHTML)
        .header(TurboHttpHeaders.TURBO_FRAME, "dom_id")
      //end::turboviewrequest[]

      val response = httpClient.toBlocking.exchange(request, classOf[String])
      assertEquals(HttpStatus.OK, response.status())
      assertTrue(response.getContentType.isPresent)
      assertEquals(TurboMediaType.TURBO_STREAM, response.getContentType.get().toString)
      assertEquals(
        //tag::turboviewresponse[]
        """<turbo-stream action="append" target="dom_id">""" +
          "<template>" +
            "<h1>fruit: Banana</h1>\n" +
            "<h2>color: Yellow</h2>\n" +
          "</template>" +
        "</turbo-stream>"
        //end::turboviewresponse[]
        , response.body()
      )
    }.get

object TurboStreamViewTest:

  @Requires(property = "spec.name", value = "TurboViewTest")
  @Controller
  class FruitController:

    //tag::turboview[]
    @Produces(Array(MediaType.TEXT_HTML, TurboMediaType.TURBO_STREAM))
    @TurboStreamView(value = "fruit", action = TurboStreamAction.APPEND)
    @Get("/turbofruit")
    def show(): util.Map[String, Any] =
      Map("fruit" -> Fruit("Banana", "Yellow")).asJava
    //end::turboview[]
