package io.micronaut.views.docs.soy

import io.micronaut.context.annotation.Requires
import io.micronaut.http.HttpResponse
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.views.View

import scala.jdk.CollectionConverters.*

@Requires(property = "spec.name", value = "soy")
//tag::clazz[]
@Controller("/soy")
class SoyController:

  @View("sample.home")
  @Get
  def home(): HttpResponse[?] =
    HttpResponse.ok(Map("loggedIn" -> true, "username" -> "sgammon").asJava)
//end::clazz[]
