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
package io.micronaut.views.soy;

import com.google.template.soy.SoyFileSet;
import com.google.template.soy.error.SoyCompilationException;
import com.google.template.soy.jbcsrc.api.SoySauce;
import io.micronaut.context.annotation.Replaces;
import io.micronaut.context.annotation.Requires;
import io.micronaut.context.env.DevelopmentActive;
import io.micronaut.context.watch.ResourceChange;
import io.micronaut.core.annotation.Internal;
import io.micronaut.core.io.Writable;
import io.micronaut.http.HttpRequest;
import io.micronaut.views.ReloadableViewsRenderer;
import io.micronaut.views.ViewsConfiguration;
import io.micronaut.views.csp.CspConfiguration;
import io.micronaut.views.exceptions.ViewRenderingException;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The Soy renderer of development mode: it compiles the file set again when a Soy file changes, and renders the
 * latest compilation from then on. The production {@link SoySauceViewsRenderer} renders the templates it compiled
 * when it was created.
 *
 * @param <T> The model type
 * @author graemerocher
 * @since 6.4.0
 */
@Internal
@Requires(classes = SoySauce.class)
@Requires(classes = HttpRequest.class)
@DevelopmentActive
@Singleton
@Replaces(SoySauceViewsRenderer.class)
final class DevelopmentSoySauceViewsRenderer<T> extends SoySauceViewsRenderer<T>
    implements ReloadableViewsRenderer<T, HttpRequest<?>> {

    private static final Logger LOG = LoggerFactory.getLogger(DevelopmentSoySauceViewsRenderer.class);

    private final boolean precompiled;
    /**
     * The latest templates that compiled, and the failure of the latest compilation, if it failed.
     */
    private final AtomicReference<Compilation> compilation;

    /**
     * @param viewsConfiguration Views configuration properties.
     * @param cspConfiguration Content-Security-Policy configuration.
     * @param namingMapProvider Soy naming map provider
     * @param soyConfiguration   Soy configuration properties.
     */
    @Inject
    DevelopmentSoySauceViewsRenderer(ViewsConfiguration viewsConfiguration,
                                     @Nullable CspConfiguration cspConfiguration,
                                     @Nullable SoyNamingMapProvider namingMapProvider,
                                     SoyViewsRendererConfigurationProperties soyConfiguration) {
        // the provider is asked once, so that what is reloaded follows the templates the renderer started with
        this(viewsConfiguration, cspConfiguration, namingMapProvider, soyConfiguration, soyConfiguration.getCompiledTemplates());
    }

    private DevelopmentSoySauceViewsRenderer(ViewsConfiguration viewsConfiguration,
                                             @Nullable CspConfiguration cspConfiguration,
                                             @Nullable SoyNamingMapProvider namingMapProvider,
                                             SoyViewsRendererConfigurationProperties soyConfiguration,
                                             @Nullable SoySauce compiledTemplates) {
        super(viewsConfiguration, cspConfiguration, namingMapProvider, soyConfiguration, compiledTemplates);
        this.precompiled = compiledTemplates != null;
        this.compilation = new AtomicReference<>(new Compilation(soySauce, null));
    }

    /**
     * The Soy files: a change to one compiles the file set again.
     *
     * @return {@code soy}
     */
    @Override
    public @NonNull Set<String> extensions() {
        return Set.of("soy");
    }

    /**
     * Compiles the file set again, as the {@link SoyFileSetProvider} provides it, and renders the new templates
     * from then on. A provider whose file set reads its files from URLs or files, such as one built with
     * {@link SoyTemplateSources}, reads the edited files. While the file set does not compile, rendering fails
     * with the compilation error, until a change compiles it again. Templates the provider precompiled are left
     * as they are: they are classes, and follow the class reload.
     *
     * @param change The Soy files that changed or went
     */
    @Override
    public void reload(@NonNull ResourceChange change) {
        if (precompiled) {
            return;
        }
        try {
            compilation.set(new Compilation(compile(), null));
        } catch (ViewRenderingException e) {
            LOG.error("{}", e.getMessage());
            failed(e);
        } catch (RuntimeException e) {
            // the provider failed to build the file set, for example because a file it adds was removed
            LOG.error("Soy file set could not be built: {}", e.getMessage());
            failed(new ViewRenderingException("Soy file set could not be built: " + e.getMessage(), e));
        }
    }

    @Override
    public @NonNull Writable render(@NonNull String viewName, @Nullable T data, @Nullable HttpRequest<?> request) {
        Compilation latest = compilation.get();
        if (latest.failure() != null) {
            throw latest.failure();
        }
        return render(latest.templates(), viewName, data, request);
    }

    /**
     * Whether the latest compilation has the view. While the file set does not compile, every view exists, so that
     * rendering one, such as a template just added with an error, reports the compilation error.
     *
     * @param view The view name
     * @return Whether the view exists
     */
    @Override
    public boolean exists(@NonNull String view) {
        Compilation latest = compilation.get();
        return latest.failure() != null || latest.templates().hasTemplate(view);
    }

    /**
     * The latest compilation failed: the templates of the last one that compiled are kept.
     *
     * @param failure The failure
     */
    private void failed(ViewRenderingException failure) {
        compilation.updateAndGet(latest -> new Compilation(latest.templates(), failure));
    }

    private SoySauce compile() {
        SoyFileSet fileSet = soyMicronautConfiguration.getFileSet();
        if (fileSet == null) {
            throw new IllegalStateException(
                "Unable to load Soy templates: no file set, no compiled templates provided.");
        }
        try {
            return fileSet.compileTemplates();
        } catch (SoyCompilationException se) {
            throw new ViewRenderingException(
                "Soy template compilation failed: " + se.getMessage(), se);
        }
    }

    /**
     * A compilation of the file set: the templates that compiled last, and the failure of this compilation, if it
     * failed.
     *
     * @param templates The templates
     * @param failure The failure, if any
     */
    private record Compilation(SoySauce templates, @Nullable ViewRenderingException failure) {
    }
}
