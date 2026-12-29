package io.micronaut.views

import io.micronaut.context.BeanContext
import io.micronaut.context.annotation.Property
import io.micronaut.context.annotation.Requires
import io.micronaut.core.annotation.Introspected
import io.micronaut.core.util.StringUtils
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Produces
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.runtime.ApplicationConfiguration
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import io.micronaut.views.model.ConfigViewModelProcessor
import io.micronaut.views.model.FruitsController
import io.micronaut.views.model.ViewModelProcessor
import io.micronaut.views.turbo.TurboFrame
import io.micronaut.views.turbo.TurboStream
import io.micronaut.views.turbo.TurboStreamAction
import io.micronaut.views.turbo.http.TurboMediaType
import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import scala.beans.BeanProperty
import scala.compiletime.uninitialized

@Property(name = "spec.name", value = "ModelAndViewSpec")
@Property(name = "micronaut.views.soy.enabled", value = StringUtils.FALSE)
@Property(name = "micronaut.security.views-model-decorator.enabled", value = StringUtils.FALSE)
@Property(name = "micronaut.application.name", value = "test")
@Property(name = "micronaut.security.enabled", value = StringUtils.FALSE)
@MicronautTest
class ModelAndViewTest:

  @Inject
  @Client("/")
  var httpClient: HttpClient = uninitialized

  @Inject
  var beanContext: BeanContext = uninitialized

  @Test
  def aViewModelCanBeAnyObject(): Unit =
    val html = page("/")

    assertTrue(html.contains("<h1>fruit: apple</h1>"))
    assertTrue(html.contains("<h1>color: red</h1>"))

  @Test
  def returningANullModelCausesA404(): Unit =
    assertTrue(beanContext.containsBean(classOf[FruitsController]))

    val e = assertThrows(classOf[HttpClientResponseException],
      () => httpClient.toBlocking.exchange(HttpRequest.GET[Any]("/null"), classOf[String]))

    assertEquals(HttpStatus.NOT_FOUND, e.getStatus)

  @Test
  def aViewModelCanBeAMap(): Unit =
    val html = page("/map")

    assertTrue(html.contains("<h1>fruit: orange</h1>"))
    assertTrue(html.contains("<h1>color: orange</h1>"))

  @Test
  def modelsCanBeDynamicallyEnhanced(): Unit =
    val html = page("/processor")

    assertTrue(beanContext.containsBean(classOf[ConfigViewModelProcessor[?]]))
    assertTrue(html.contains("<h1>config: test</h1>"))

  @Test
  def viewModelProcessorsWorkWithControllersReturningPOJOs(): Unit =
    var html = page("/pojo-processor")

    assertTrue(beanContext.containsBean(classOf[ConfigViewModelProcessor[?]]))
    assertTrue(html.contains("<h1>config: test</h1>"))

    val client = httpClient.toBlocking
    html = client.retrieve(
      HttpRequest.GET[Any]("/turboStreamBuilderWithProcessor").accept(TurboMediaType.TURBO_STREAM))
    assertTrue(html.contains("<h1>config: test</h1>"))

    html = client.retrieve(HttpRequest.GET[Any]("/turboFrameBuilderWithProcessor").accept(MediaType.TEXT_HTML))
    assertTrue(html.startsWith("<turbo-frame>"))
    assertTrue(html.endsWith("</turbo-frame>"))
    assertTrue(html.contains("<h1>config: test</h1>"))

  private def page(path: String): String =
    assertTrue(beanContext.containsBean(classOf[FruitsController]))
    val response = httpClient.toBlocking.exchange(HttpRequest.GET[Any](path), classOf[String])
    assertEquals(HttpStatus.OK, response.status())
    assertNotNull(response.body())
    response.body()

object ModelAndViewTest:

  @Requires(property = "spec.name", value = "ModelAndViewSpec")
  @Controller
  class ViewModelProcessorController:

    @View("fruits-processor")
    @Get("/pojo-processor")
    def pojoProcessor(): Fruit = Fruit("orange", "orange")

    @Produces(Array(TurboMediaType.TURBO_STREAM))
    @Get("/turboStreamBuilderWithProcessor")
    def turboStreamBuilder(): TurboStream.Builder =
      TurboStream.builder()
        .action(TurboStreamAction.REPLACE)
        .template("fruits-processor", Fruit("orange", "orange"))

    @Produces(Array(MediaType.TEXT_HTML))
    @Get("/turboFrameBuilderWithProcessor")
    def turboFrameBuilder(): TurboFrame.Builder =
      TurboFrame.builder()
        .templateView("fruits-processor")
        .templateModel(Fruit("orange", "orange"))
        .asInstanceOf[TurboFrame.Builder]

  @Introspected
  abstract class AbstractView:
    @BeanProperty
    var applicationName: String = uninitialized

  @Introspected
  class Fruit(val name: String, val color: String) extends AbstractView

  @Requires(property = "spec.name", value = "ModelAndViewSpec")
  @Singleton
  class CustomViewModelProcessor[R](config: ApplicationConfiguration) extends ViewModelProcessor[AbstractView, R]:

    override def process(request: R, modelAndView: ModelAndView[AbstractView]): Unit =
      modelAndView.getModel.ifPresent: model =>
        config.getName.ifPresent(name => model.applicationName = name)
