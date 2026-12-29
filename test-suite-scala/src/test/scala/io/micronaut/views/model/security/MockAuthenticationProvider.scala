package io.micronaut.views.model.security

import io.micronaut.http.HttpRequest
import io.micronaut.security.authentication.AuthenticationRequest
import io.micronaut.security.authentication.AuthenticationResponse
import io.micronaut.security.authentication.provider.HttpRequestAuthenticationProvider
import jakarta.inject.Singleton

import scala.jdk.CollectionConverters.*

@Singleton
class MockAuthenticationProvider[B] extends HttpRequestAuthenticationProvider[B]:

  override def authenticate(
    httpRequest: HttpRequest[B],
    authenticationRequest: AuthenticationRequest[String, String]
  ): AuthenticationResponse =
    AuthenticationResponse.success(
      authenticationRequest.getIdentity,
      Map[String, AnyRef]("email" -> "john@email.com").asJava
    )
