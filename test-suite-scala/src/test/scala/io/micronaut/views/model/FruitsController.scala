package io.micronaut.views.model

import io.micronaut.context.annotation.Requires
import io.micronaut.core.annotation.Introspected
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import io.micronaut.views.ModelAndView
import io.micronaut.views.View

import java.util
import scala.beans.BeanProperty
import scala.collection.mutable
import scala.jdk.CollectionConverters.*

@Secured(Array(SecurityRule.IS_ANONYMOUS))
@Requires(property = "spec.name", value = "ModelAndViewSpec")
@Controller
class FruitsController:

  import FruitsController.Fruit

  //tag::pojo[]
  @View("fruits")
  @Get
  def index(): Fruit = Fruit("apple", "red")
  //end::pojo[]

  @View("fruits")
  @Get("/null")
  def nullModel(): Any = null

  @View("fruits")
  @Get("/map")
  def collectionModel(): util.Map[String, Any] =
    mutable.Map[String, Any]("fruit" -> Fruit("orange", "orange")).asJava

  @Get("/processor")
  def processor(): ModelAndView[util.Map[String, Any]] =
    ModelAndView("fruits-processor", mutable.Map[String, Any]("fruit" -> Fruit("orange", "orange")).asJava)

object FruitsController:

  @Introspected
  case class Fruit(@BeanProperty name: String, @BeanProperty color: String)
