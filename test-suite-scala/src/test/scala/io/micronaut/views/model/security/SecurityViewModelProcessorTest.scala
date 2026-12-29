package io.micronaut.views.model.security

import io.micronaut.context.ApplicationContext
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.runtime.server.EmbeddedServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*
import scala.util.Using

class SecurityViewModelProcessorTest:

  @Test
  def ifMicronautSecurityViewsModelDecoratorEnabledFalseSecurityViewsModelDecoratorBeanDoesNotExist(): Unit =
    Using.resource(ApplicationContext.run(Map[String, AnyRef](
      "micronaut.views.soy.enabled" -> StringUtils.FALSE,
      "micronaut.security.views-model-decorator.enabled" -> StringUtils.FALSE
    ).asJava)): context =>
      assertFalse(context.containsBean(classOf[SecurityViewModelProcessor]))

  @Test
  def byDefaultSecurityViewsModelDecoratorBeanExists(): Unit =
    Using.resource(ApplicationContext.run(Map[String, AnyRef](
      "micronaut.views.soy.enabled" -> StringUtils.FALSE
    ).asJava)): context =>
      assertTrue(context.containsBean(classOf[SecurityViewModelProcessor]))

  @Test
  def aCustomSecurityPropertyNameCanBeInjectedToTheModel(): Unit =
    val html = booksPage("micronaut.security.views-model-decorator.security-key" -> "securitycustom")

    assertFalse(html.contains("User: john"))
    assertTrue(html.contains("Custom: john"))

  @Test
  def securityPropertyIsInjectedToTheModel(): Unit =
    val html = booksPage()

    assertTrue(html.contains("User: john email: john@email.com"))
    assertTrue(html.contains("Developing Microservices"))

  private def booksPage(properties: (String, AnyRef)*): String =
    val configuration = Map[String, AnyRef](
      "spec.name" -> "SecurityViewModelProcessorSpec",
      "micronaut.views.soy.enabled" -> StringUtils.FALSE
    ) ++ properties
    Using.Manager { use =>
      val embeddedServer = use(ApplicationContext.run(classOf[EmbeddedServer], configuration.asJava))
      val httpClient = use(HttpClient.create(embeddedServer.getURL))
      assertTrue(embeddedServer.getApplicationContext.containsBean(classOf[BooksController]))
      assertTrue(embeddedServer.getApplicationContext.containsBean(classOf[MockAuthenticationProvider[?]]))
      assertTrue(embeddedServer.getApplicationContext.containsBean(classOf[SecurityViewModelProcessor]))

      val request = HttpRequest.GET[Any]("/").basicAuth("john", "secret")
      val response = httpClient.toBlocking.exchange(request, classOf[String])
      assertEquals(HttpStatus.OK, response.status())
      assertNotNull(response.body())
      response.body()
    }.get
