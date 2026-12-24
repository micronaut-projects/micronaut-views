package io.micronaut.views.model.security

import io.micronaut.context.annotation.Requires
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import io.micronaut.views.View

import java.util
import scala.jdk.CollectionConverters.*

@Requires(property = "spec.name", value = "SecurityViewModelProcessorSpec")
//tag::class[]
@Controller("/")
class BooksController:

  @Secured(Array(SecurityRule.IS_AUTHENTICATED))
  @View("securitydecorator")
  @Get
  def index(): util.Map[String, Any] =
    Map("books" -> List("Developing Microservices").asJava).asJava
//end::class[]
