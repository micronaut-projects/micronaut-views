package io.micronaut.views.model

import io.micronaut.context.annotation.Requires
import io.micronaut.runtime.ApplicationConfiguration
import io.micronaut.views.ModelAndView
import jakarta.inject.Singleton

import java.util

@Requires(property = "spec.name", value = "ModelAndViewSpec")
//tag::class[]
@Singleton // <1>
class ConfigViewModelProcessor[R](config: ApplicationConfiguration)
    extends ViewModelProcessor[util.Map[String, Any], R]:

  override def process(request: R, modelAndView: ModelAndView[util.Map[String, Any]]): Unit =
    modelAndView.getModel.ifPresent: model =>
      config.getName.ifPresent(name => model.put("applicationName", name))
//end::class[]
