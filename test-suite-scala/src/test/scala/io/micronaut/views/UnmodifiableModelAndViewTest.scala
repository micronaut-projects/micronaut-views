package io.micronaut.views

import io.micronaut.context.ApplicationContext
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.runtime.server.EmbeddedServer
import io.micronaut.views.model.UnmodifiableFruitsController
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*
import scala.util.Using

// Issue: https://github.com/micronaut-projects/micronaut-views/issues/336
class UnmodifiableModelAndViewTest:

  @Test
  def anUnmodifiableViewModelReportsErrorButDoesNotCrash(): Unit =
    assertSecurityIsAdded("/unmodifiable")

  @Test
  def aModifiableViewModelStillAddsSecurity(): Unit =
    assertSecurityIsAdded("/modifiable")

  private def assertSecurityIsAdded(path: String): Unit =
    val configuration = Map[String, AnyRef](
      "spec.name" -> "UnmodifiableModelAndViewSpec",
      "micronaut.views.soy.enabled" -> StringUtils.FALSE
    )
    Using.Manager { use =>
      val embeddedServer = use(ApplicationContext.run(classOf[EmbeddedServer], configuration.asJava))
      val httpClient = use(HttpClient.create(embeddedServer.getURL))
      assertTrue(embeddedServer.getApplicationContext.containsBean(classOf[UnmodifiableFruitsController]))

      val request = HttpRequest.GET[Any](path).basicAuth("john", "secret")
      val response = httpClient.toBlocking.exchange(request, classOf[String])
      assertEquals(HttpStatus.OK, response.status())
      val html = response.body()
      assertNotNull(html)
      assertTrue(html.contains("<blink>Security was added</blink>"))
      assertTrue(html.contains("<h1>fruit: plum</h1>"))
      assertTrue(html.contains("<h1>color: plum</h1>"))
    }.get
