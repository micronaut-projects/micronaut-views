package io.micronaut.views.docs.htmx

import io.micronaut.context.annotation.Property
import io.micronaut.context.annotation.Requires
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Post
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.views.ModelAndView
import io.micronaut.views.docs.turbo.Fruit
import io.micronaut.views.htmx.http.HtmxRequestHeaders
import io.micronaut.views.htmx.http.HtmxResponse
import io.micronaut.views.htmx.http.HtmxResponseHeaders
import org.jspecify.annotations.Nullable
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import java.util
import scala.jdk.CollectionConverters.*

@Property(name = "micronaut.views.soy.enabled", value = StringUtils.FALSE)
@Property(name = "micronaut.security.enabled", value = StringUtils.FALSE)
@Property(name = "spec.name", value = "HtmxRequestHeadersTest")
@MicronautTest
class HtmxTest:

  @Test
  def testHtmxRequestHeaders(@Client("/") httpClient: HttpClient): Unit =
    val client = httpClient.toBlocking
    var html = client.retrieve(HttpRequest.GET[Any]("/fruits/htmx").header("HX-Request", StringUtils.TRUE))
    assertEquals("<h1>fruit: Apple</h1>\n<h2>color: Red</h2>\n", html)

    html = client.retrieve(HttpRequest.GET[Any]("/fruits/htmx"))
    assertTrue(html.contains("<!DOCTYPE html>"))
    assertTrue(html.contains("<h1>fruit: Apple</h1>"))
    assertFalse(html.contains("$"))

  @Test
  def testOutOfBandSwaps(@Client("/") httpClient: HttpClient): Unit =
    val client = httpClient.toBlocking
    val html = client.retrieve(
      HttpRequest.POST("/fruits/htmx", util.Map.of[String, String]()).header("HX-Request", StringUtils.TRUE)
    )
    assertEquals(
      "<h1>fruit: Apple</h1>\n<h2>color: Red</h2>\n" +
        """<div id="message" hx-swap-oob="true">Swap me directly!</div>""",
      html
    )

  @Test
  def htmxResponseHeaders(@Client("/") httpClient: HttpClient): Unit =
    val client = httpClient.toBlocking
    val response: HttpResponse[?] = client.exchange(
      HttpRequest.GET[Any]("/fruits/htmx/responseHeaders").header("HX-Request", StringUtils.TRUE)
    )
    assertEquals(StringUtils.TRUE, response.getHeaders.get("HX-Refresh"))

object HtmxTest:

  @Requires(property = "spec.name", value = "HtmxRequestHeadersTest")
  @Controller("/fruits/htmx")
  class HtmxRequestHeadersController:

    //tag::htmxRequestHeaders[]
    @Get
    def index(@Nullable htmxRequestHeaders: HtmxRequestHeaders | Null): ModelAndView[util.Map[String, Any]] =
      val model = Map[String, Any]("fruit" -> Fruit("Apple", "Red")).asJava
      if htmxRequestHeaders != null then ModelAndView("fruit", model)
      else ModelAndView("fruits", model)
    //end::htmxRequestHeaders[]

    //tag::outOfBandSwaps[]
    @Post
    def outOfBandSwaps(htmxRequestHeaders: HtmxRequestHeaders): HtmxResponse[?] =
      HtmxResponse.builder[util.Map[String, Any]]()
        .modelAndView(ModelAndView("fruit", Map[String, Any]("fruit" -> Fruit("Apple", "Red")).asJava))
        .modelAndView(ModelAndView("swap", Map.empty[String, Any].asJava))
        .build()
    //end::outOfBandSwaps[]

    //tag::htmxResponseHeaders[]
    @Get("/responseHeaders")
    def htmxResponseHeaders(htmxRequestHeaders: HtmxRequestHeaders): HttpResponse[?] =
      HttpResponse.ok().header(HtmxResponseHeaders.HX_REFRESH, StringUtils.TRUE)
    //end::htmxResponseHeaders[]
