package io.micronaut.views.docs.fieldset

import io.micronaut.core.annotation.Introspected

import scala.beans.BeanProperty

@Introspected
case class Book(@BeanProperty title: String, @BeanProperty pages: Int)
