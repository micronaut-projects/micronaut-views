package io.micronaut.views.docs.views

import io.micronaut.context.annotation.Property
import io.micronaut.core.util.StringUtils
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import scala.compiletime.uninitialized

@Property(name = "micronaut.views.soy.enabled", value = StringUtils.FALSE)
@Property(name = "micronaut.security.enabled", value = StringUtils.FALSE)
@Property(name = "spec.name", value = "ViewsControllerTest")
@MicronautTest
class ViewsControllerTest:

  @Inject
  @Client("/")
  var httpClient: HttpClient = uninitialized

  @Test
  def aViewCanBeRenderedFromAMapAPojoOrAModelAndView(): Unit =
    val client = httpClient.toBlocking
    for path <- List("/views", "/views/pojo", "/views/modelAndView") do
      val html = client.retrieve(path)
      assertTrue(html.contains("<h1>username: <span>sdelamo</span></h1>"), path)
