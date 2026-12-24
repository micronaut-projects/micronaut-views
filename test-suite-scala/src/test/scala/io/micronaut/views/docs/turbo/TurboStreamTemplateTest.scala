package io.micronaut.views.docs.turbo

import io.micronaut.context.ApplicationContext
import io.micronaut.core.util.StringUtils
import io.micronaut.views.turbo.TurboStream
import io.micronaut.views.turbo.TurboStreamAction
import io.micronaut.views.turbo.TurboStreamRenderer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

import java.io.StringWriter
import scala.jdk.CollectionConverters.*
import scala.util.Using

class TurboStreamTemplateTest:

  @Test
  def turboRendererAllowsYouToRenderTemplates(): Unit =
    val configuration = Map[String, AnyRef]("micronaut.views.soy.enabled" -> StringUtils.FALSE)
    Using.resource(ApplicationContext.run(configuration.asJava)): context =>
      val turboStreamRenderer = context.getBean(classOf[TurboStreamRenderer[Any]])
      //tag::turbostreamrenderer[]
      val view = "fruit"
      val model = Map("fruit" -> Fruit("Banana", "Yellow")).asJava
      val builder = TurboStream.builder()
        .action(TurboStreamAction.APPEND)
        .targetDomId("dom_id")
        .template(view, model)
      val writable = turboStreamRenderer.render(builder, null)
      //end::turbostreamrenderer[]

      assertTrue(writable.isPresent)
      val writer = StringWriter()
      writable.get().writeTo(writer)
      assertEquals(
        """<turbo-stream action="append" target="dom_id">""" +
          "<template>" +
          "<h1>fruit: Banana</h1>\n" +
          "<h2>color: Yellow</h2>\n" +
          "</template>" +
          "</turbo-stream>",
        writer.toString
      )
