package io.micronaut.views.docs.soy

import io.micronaut.context.annotation.Property
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import scala.compiletime.uninitialized

@Property(name = "micronaut.security.enabled", value = StringUtils.FALSE)
@Property(name = "spec.name", value = "soy")
@Property(name = "micronaut.views.velocity.enabled", value = StringUtils.FALSE)
@MicronautTest
class SoyTest:

  @Inject
  @Client("/")
  var httpClient: HttpClient = uninitialized

  @Test
  def invokingSoyRendersSoyTemplateFromAControllerReturningAMap(): Unit =
    val response = httpClient.toBlocking.exchange("/soy", classOf[String])

    assertEquals(HttpStatus.OK, response.status())
    assertNotNull(response.body())
    assertTrue(response.body().contains("<h1>username: <span>sgammon</span></h1>"))
