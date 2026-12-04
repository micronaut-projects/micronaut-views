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
package io.micronaut.views.jte;

import gg.jte.ContentType;
import io.micronaut.context.watch.ResourceChange;
import io.micronaut.core.annotation.Internal;
import io.micronaut.core.io.scan.ClassPathResourceLoader;
import io.micronaut.http.HttpRequest;
import io.micronaut.views.ReloadableViewsRenderer;
import io.micronaut.views.ViewsConfiguration;
import io.micronaut.views.ViewsSourceRoots;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.nio.file.Paths;
import java.util.Set;

/**
 * What the text/html and text/plain JTE renderers of development mode share: the templates of the views source roots,
 * compiled at runtime through {@link DevelopmentJteTemplates}, and how a change reaches them.
 *
 * @param <T> type of input model.
 * @author graemerocher
 * @since 6.4.0
 */
@Internal
interface DevelopmentJteViewsRenderer<T> extends ReloadableViewsRenderer<T, HttpRequest<?>> {

    /**
     * The templates of the views source roots, compiled at runtime, or {@code null} when there are no source roots and
     * the production renderer renders.
     *
     * @return The templates
     */
    @Nullable DevelopmentJteTemplates templates();

    /**
     * The extensions of jte templates, {@code jte} and {@code kte}.
     *
     * @return The extensions
     */
    @Override
    default @NonNull Set<String> extensions() {
        return DevelopmentJteTemplates.WATCHED_EXTENSIONS;
    }

    /**
     * Has the templates the change reports, and those that use them, compiled again on their next render.
     * Precompiled templates are classes, and follow the class reload instead.
     *
     * @param change The templates that changed or went
     */
    @Override
    default void reload(@NonNull ResourceChange change) {
        DevelopmentJteTemplates templates = templates();
        if (templates != null) {
            templates.changed(change);
        }
    }

    /**
     * The templates of the views source roots for a content type, when there are source roots.
     *
     * @param viewsConfiguration Views Configuration
     * @param jteViewsRendererConfiguration JTE specific configuration
     * @param sourceRoots The views source roots, whose templates are compiled at runtime
     * @param resourceLoader The class path resource loader, whose class loader templates compiled at runtime use
     * @param contentType The content type of the templates
     * @param directory The directory, under the dynamic path, of the templates compiled at runtime
     * @return The templates, or {@code null} when there are no source roots
     */
    static @Nullable DevelopmentJteTemplates templates(ViewsConfiguration viewsConfiguration,
                                                       JteViewsRendererConfiguration jteViewsRendererConfiguration,
                                                       ViewsSourceRoots sourceRoots,
                                                       @Nullable ClassPathResourceLoader resourceLoader,
                                                       ContentType contentType,
                                                       String directory) {
        if (!sourceRoots.isEnabled()) {
            return null;
        }
        return new DevelopmentJteTemplates(viewsConfiguration, jteViewsRendererConfiguration, contentType,
            Paths.get(jteViewsRendererConfiguration.getDynamicPath()).resolve(directory), sourceRoots,
            resourceLoader != null ? resourceLoader.getClassLoader() : null);
    }
}
