package io.micronaut.views.docs.soy

import io.micronaut.context.annotation.Requires
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.views.View

import java.util

@Requires(property = "spec.name", value = "soy")
@Controller("/soy/renaming")
class SoyRenamingController:

  @View("sample.renaming")
  @Get
  def renaming(): util.Map[String, Any] = util.Map.of()
