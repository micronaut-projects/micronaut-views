package io.micronaut.views.docs.fieldset

import io.micronaut.serde.annotation.Serdeable
import io.micronaut.views.fields.annotations.InputHidden
import io.micronaut.views.fields.annotations.Select
import jakarta.validation.constraints.NotNull

//tag::clazz[]
@Serdeable
case class BookAuthorSave(
  @NotNull @InputHidden bookId: java.lang.Long,
  @NotNull @Select(fetcher = classOf[AuthorFetcher]) authorId: java.lang.Long
)
//end::clazz[]
