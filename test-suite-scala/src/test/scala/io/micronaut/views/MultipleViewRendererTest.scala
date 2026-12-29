package io.micronaut.views

import com.github.jknack.handlebars.Handlebars
import io.micronaut.context.annotation.Property
import io.micronaut.context.annotation.Replaces
import io.micronaut.context.annotation.Requires
import io.micronaut.core.io.scan.ClassPathResourceLoader
import io.micronaut.core.order.Ordered
import io.micronaut.core.util.StringUtils
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Produces
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.views.handlebars.HandlebarsViewsRenderer
import io.micronaut.views.handlebars.HandlebarsViewsRendererConfiguration
import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import java.util
import scala.compiletime.uninitialized

@Property(name = "spec.name", value = "MultipleViewRendererSpec")
@Property(name = "micronaut.security.enabled", value = StringUtils.FALSE)
@Property(name = "micronaut.views.soy.enabled", value = StringUtils.FALSE)
@MicronautTest
class MultipleViewRendererTest:

  @Inject
  @Client("/")
  var httpClient: HttpClient = uninitialized

  @Test
  def multipleViewsRendererArePossible(): Unit =
    val client = httpClient.toBlocking

    assertTrue(client.retrieve("/stark").contains("John Snow"))
    assertTrue(client.retrieve("/targaryen").contains("Aegon Targaryen"))

  @Test
  def viewsWithSameNameAreSelectedWithViewsRendererOrder(): Unit =
    assertTrue(httpClient.toBlocking.retrieve("/johnsnow").contains("John Snow"))

object MultipleViewRendererTest:

  @Requires(property = "spec.name", value = "MultipleViewRendererSpec")
  @Produces(Array(MediaType.TEXT_HTML))
  @Requires(property = "micronaut.views.handlebars.enabled", notEquals = StringUtils.FALSE)
  @Requires(classes = Array(classOf[Handlebars]))
  @Replaces(classOf[HandlebarsViewsRenderer[?, ?]])
  @Singleton
  class CustomHandlebarsViewsRenderer[T, R](
    viewsConfiguration: ViewsConfiguration,
    resourceLoader: ClassPathResourceLoader,
    handlebarsViewsRendererConfiguration: HandlebarsViewsRendererConfiguration,
    handlebars: Handlebars
  ) extends HandlebarsViewsRenderer[T, R](viewsConfiguration, resourceLoader, handlebarsViewsRendererConfiguration, handlebars):

    override def getOrder: Int = Ordered.HIGHEST_PRECEDENCE + 100

  @Requires(property = "spec.name", value = "MultipleViewRendererSpec")
  @Controller
  class GotController:

    @View("stark")
    @Get("/stark")
    def stark(): util.Map[String, Any] = util.HashMap()

    @View("johnsnow")
    @Get("/johnsnow")
    def johnsnow(): util.Map[String, Any] = util.HashMap()

    @View("targaryen")
    @Get("/targaryen")
    def targaryen(): util.Map[String, Any] = util.HashMap()
