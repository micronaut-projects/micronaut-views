package io.micronaut.views.docs.turbo

import scala.beans.BeanProperty

case class Message(@BeanProperty id: Long, @BeanProperty name: String, @BeanProperty content: String)
