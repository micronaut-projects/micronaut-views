package io.micronaut.views.docs.soy

import com.google.template.soy.SoyFileSet
import io.micronaut.context.annotation.Requires
import io.micronaut.core.io.ResourceLoader
import io.micronaut.views.ViewsConfiguration
import io.micronaut.views.soy.SoyFileSetProvider
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory

import java.io.File
import java.net.URISyntaxException

@Requires(property = "spec.name", value = "soy")
//tag::clazz[]
@Singleton
class CustomSoyFileSetProvider(viewsConfiguration: ViewsConfiguration, resourceLoader: ResourceLoader)
    extends SoyFileSetProvider:

  import CustomSoyFileSetProvider.*

  private val folder = viewsConfiguration.getFolder

  override def provideSoyFileSet(): SoyFileSet =
    val builder = SoyFileSet.builder()
    for template <- Views do
      resourceLoader.getResource(s"$folder/$template").ifPresent: url =>
        try builder.add(File(url.toURI))
        catch
          case e: URISyntaxException =>
            LOG.warn("URISyntaxException raised while generating the SoyFileSet for folder {}", folder, e)
    builder.build()

object CustomSoyFileSetProvider:
  private val LOG = LoggerFactory.getLogger(classOf[CustomSoyFileSetProvider])
  private val Views = List("home.soy")
//end::clazz[]
