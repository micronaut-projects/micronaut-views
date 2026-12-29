package io.micronaut.views.docs.soy

import com.google.template.soy.shared.SoyCssRenamingMap
import io.micronaut.context.annotation.Requires
import io.micronaut.core.io.ResourceLoader
import io.micronaut.core.`type`.Argument
import io.micronaut.json.JsonMapper
import io.micronaut.views.soy.SoyNamingMapProvider
import jakarta.inject.Singleton

import java.util
import scala.jdk.OptionConverters.*
import scala.util.Using

@Requires(property = "spec.name", value = "soy")
//tag::clazz[]
@Singleton
class RewriteMapProvider(resourceLoader: ResourceLoader, jsonMapper: JsonMapper) extends SoyNamingMapProvider:

  import RewriteMapProvider.*

  // load the renaming map embedded as a resource
  private val renamingMap: util.Map[String, String] =
    resourceLoader.getResourceAsStream(RenamingMapName).toScala match
      case Some(json) =>
        Using.resource(json)(jsonMapper.readValue(_, Argument.mapOf(classOf[String], classOf[String])))
      case None => util.Map.of()

  /**
   * Provide a CSS renaming map to Soy/Micronaut.
   *
   * @return Inflated Soy CSS renaming map.
   */
  override def cssRenamingMap(): SoyCssRenamingMap =
    // (or whatever logic you need to rewrite the class)
    renamingMap.get(_)

object RewriteMapProvider:
  /** Filename for the JSON class renaming map. */
  private val RenamingMapName = "renaming-map.json"
//end::clazz[]
