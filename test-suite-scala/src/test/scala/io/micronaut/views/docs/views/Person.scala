package io.micronaut.views.docs.views

import io.micronaut.core.annotation.Introspected

@Introspected
case class Person(username: String, loggedIn: Boolean)
