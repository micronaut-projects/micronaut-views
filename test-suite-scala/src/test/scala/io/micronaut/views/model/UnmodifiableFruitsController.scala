package io.micronaut.views.model

import io.micronaut.context.annotation.Requires
import io.micronaut.core.annotation.Introspected
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import io.micronaut.views.View

import java.util
import scala.beans.BeanProperty
import scala.collection.mutable
import scala.jdk.CollectionConverters.*

@Secured(Array(SecurityRule.IS_AUTHENTICATED))
@Requires(property = "spec.name", value = "UnmodifiableModelAndViewSpec")
@Controller
class UnmodifiableFruitsController:

  import UnmodifiableFruitsController.Fruit

  @View("unmodifiablefruits")
  @Get("/unmodifiable")
  def unmodifiableModel(): util.Map[String, Any] =
    Map("fruit" -> Fruit("plum", "plum")).asJava

  @View("unmodifiablefruits")
  @Get("/modifiable")
  def modifiableModel(): util.Map[String, Any] =
    mutable.Map[String, Any]("fruit" -> Fruit("plum", "plum")).asJava

object UnmodifiableFruitsController:

  @Introspected
  case class Fruit(@BeanProperty name: String, @BeanProperty color: String)
