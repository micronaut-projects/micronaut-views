package io.micronaut.views.docs.turbo

import io.micronaut.serde.annotation.Serdeable

import scala.beans.BeanProperty

@Serdeable
case class Fruit(@BeanProperty name: String, @BeanProperty color: String)
