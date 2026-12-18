/*
 * Copyright 2017-2026 original authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.micronaut.views.react;

import io.micronaut.context.annotation.ConfigurationProperties;
import io.micronaut.core.bind.annotation.Bindable;

/**
 * The configuration of the props a React component is given. It is bound from the properties of
 * {@link ReactViewsRendererConfiguration}, and is an interface of its own so that an implementation of that one
 * which was written for an earlier release compiles and runs as it did.
 *
 * @since 6.3.2
 */
@ConfigurationProperties(ReactViewsRendererConfiguration.PREFIX)
public interface ReactViewsPropsConfiguration {

    /**
     * Whether a component is given its props as JSON: the props are written by the {@code JsonMapper} of the
     * application, and what the component reads is what that JSON says, on the server as in the browser.
     *
     * <p>Without it the component reads the Java object, property by property, on the server, and the browser is
     * handed what {@code JSON.stringify} makes of that. The two differ from what a controller of the same
     * application answers with for the same object: an enum is no string, a date is a Java object, and what the
     * annotations of JSON say of names and of what is left out is not followed. With it, the props of a page are
     * what the mapper writes for the object, which is what a controller answers with unless the route restricts
     * its response, as with {@code @JsonView}: the mapper is called as it is, and no view of a route is applied. A
     * method of a props object cannot be called then, since JSON has none; a component that does so cannot be made
     * live in a browser either way.</p>
     *
     * @return whether the props are written as JSON and read from it. Defaults to false, which is how it was.
     */
    @Bindable(defaultValue = "false")
    boolean isPropsAsJson();
}
