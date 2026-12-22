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
package io.micronaut.views.jinjava;

import com.hubspot.jinjava.JinjavaConfig;
import com.hubspot.jinjava.el.JinjavaInterpreterResolver;
import com.hubspot.jinjava.el.TypeConvertingMapELResolver;
import com.hubspot.jinjava.el.ext.JinjavaBeanELResolver;
import com.hubspot.jinjava.el.ext.JinjavaListELResolver;
import io.micronaut.context.env.DevelopmentActive;
import io.micronaut.core.annotation.Internal;
import jakarta.inject.Singleton;
import jinjava.javax.el.ArrayELResolver;
import jinjava.javax.el.CompositeELResolver;
import jinjava.javax.el.ELResolver;
import jinjava.javax.el.ResourceBundleELResolver;

/**
 * Gives the Jinjava engine of a context in development mode an EL resolver of its own, in development mode only. Jinjava's
 * default resolvers are static, and their {@code BeanELResolver} caches every class a template reads, strongly and for
 * good: one held by the parent tier would keep every generation that rendered a template. A copy of the default resolver
 * goes with its context. A resolver the application set itself is left as it is.
 *
 * <p>{@link JinjavaFactory} builds the configuration through this bean once the configuration bean is created, so after
 * every listener of the configuration has chosen its resolver, read-only or read-write.</p>
 *
 * @since 6.4.0
 */
@Internal
@Singleton
@DevelopmentActive
final class JinjavaDevelopmentElResolver {

    /**
     * @param config The configuration, as the application's listeners left it
     * @return The configuration it builds, with a copy of the default resolver in place of the default
     */
    JinjavaConfig build(JinjavaConfig.Builder config) {
        // the builder has no getter: what it builds tells which resolver it holds
        JinjavaConfig built = config.build();
        ELResolver configured = built.getElResolver();
        if (configured == JinjavaInterpreterResolver.DEFAULT_RESOLVER_READ_ONLY) {
            return config.withElResolver(copyOfDefault(true)).build();
        }
        if (configured == JinjavaInterpreterResolver.DEFAULT_RESOLVER_READ_WRITE) {
            return config.withElResolver(copyOfDefault(false)).build();
        }
        return built;
    }

    /**
     * @param readOnly Whether the resolver is read only
     * @return What {@link JinjavaInterpreterResolver} builds its default resolvers from
     */
    private static ELResolver copyOfDefault(boolean readOnly) {
        CompositeELResolver resolver = new CompositeELResolver();
        resolver.add(new ArrayELResolver(readOnly));
        resolver.add(new JinjavaListELResolver(readOnly));
        resolver.add(new TypeConvertingMapELResolver(readOnly));
        resolver.add(new ResourceBundleELResolver());
        resolver.add(new JinjavaBeanELResolver(readOnly));
        return resolver;
    }
}
