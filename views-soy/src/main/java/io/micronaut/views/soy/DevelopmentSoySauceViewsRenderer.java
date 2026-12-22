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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /**
     * The {@code namespace} command of a Soy file, at the start of a line once comments are removed, such as
     * {@code {namespace sample.pages}}.
     */
    private static final Pattern NAMESPACE = Pattern.compile("^[ \\t]*\\{namespace\\s+([A-Za-z_][\\w.]*)", Pattern.MULTILINE);

    private final SoyTemplateSources templateSources;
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
     * @param templateSources    The Soy files of the views folder, whose files of the source roots a provider took name
     *                           the namespaces of a file set that fails
     */
    @Inject
    DevelopmentSoySauceViewsRenderer(ViewsConfiguration viewsConfiguration,
                                     @Nullable CspConfiguration cspConfiguration,
                                     @Nullable SoyNamingMapProvider namingMapProvider,
                                     SoyViewsRendererConfigurationProperties soyConfiguration,
                                     SoyTemplateSources templateSources) {
        // the provider is asked once, so that what is reloaded follows the templates the renderer started with
        this(viewsConfiguration, cspConfiguration, namingMapProvider, soyConfiguration, templateSources, soyConfiguration.getCompiledTemplates());
    }

    private DevelopmentSoySauceViewsRenderer(ViewsConfiguration viewsConfiguration,
                                             @Nullable CspConfiguration cspConfiguration,
                                             @Nullable SoyNamingMapProvider namingMapProvider,
                                             SoyViewsRendererConfigurationProperties soyConfiguration,
                                             SoyTemplateSources templateSources,
                                             @Nullable SoySauce compiledTemplates) {
        super(viewsConfiguration, cspConfiguration, namingMapProvider, soyConfiguration, compiledTemplates);
        this.templateSources = templateSources;
        this.precompiled = compiledTemplates != null;
        this.compilation = new AtomicReference<>(Compilation.compiled(soySauce));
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
        // the files of the source roots the provider takes from now on are those of this file set
        templateSources.forgetResolvedSources();
        try {
            compilation.set(Compilation.compiled(compile()));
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
     * Whether the latest compilation has the view. While the file set does not compile, a view of the last
     * compilation that did exists, and so does one in a namespace of the file set that failed or of a view a lookup
     * found in that compilation, such as a template just added with an error, so that rendering it reports the
     * compilation error. Any other view is left to the other renderers.
     *
     * @param view The view name
     * @return Whether the view exists
     */
    @Override
    public boolean exists(@NonNull String view) {
        Compilation latest = compilation.get();
        int dot = view.lastIndexOf('.');
        // a Soy template is named after its namespace, such as sample.home
        String namespace = dot > 0 ? view.substring(0, dot) : null;
        if (latest.templates().hasTemplate(view)) {
            if (namespace != null) {
                latest.foundNamespaces().add(namespace);
            }
            return true;
        }
        return latest.failure() != null && namespace != null
            && (latest.foundNamespaces().contains(namespace) || latest.failedNamespaces().contains(namespace));
    }

    /**
     * The latest compilation failed: the templates of the last one that compiled are kept, with the namespaces of
     * the files of the source roots the file set that failed was built from.
     *
     * @param failure The failure
     */
    private void failed(ViewRenderingException failure) {
        Set<String> failedNamespaces = fileSetNamespaces();
        compilation.updateAndGet(latest -> new Compilation(latest.templates(), failure, failedNamespaces, latest.foundNamespaces()));
    }

    /**
     * The namespaces of the files of the source roots the provider took through {@link SoyTemplateSources} for the
     * file set that failed, read from their text: Soy reports the errors of a file set by failing to parse or
     * analyse it as well as to compile it, so that one that does not compile names none of its namespaces itself.
     * A file the provider adds otherwise names none: its views are Soy's once a lookup found them. Read only when a
     * compilation failed.
     *
     * @return The namespaces
     */
    private Set<String> fileSetNamespaces() {
        Set<String> found = new HashSet<>();
        for (Path file : templateSources.resolvedSources()) {
            namespaceOf(file).ifPresent(found::add);
        }
        return Set.copyOf(found);
    }

    /**
     * @param file A Soy file
     * @return The namespace it declares, if it can be read
     */
    private static Optional<String> namespaceOf(Path file) {
        try {
            return declaredNamespace(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | UncheckedIOException e) {
            LOG.debug("Unable to read the Soy file {}", file, e);
            return Optional.empty();
        }
    }

    /**
     * @param source The text of a Soy file
     * @return The namespace its {@code namespace} command declares, outside comments, if it has one
     */
    static Optional<String> declaredNamespace(String source) {
        Matcher matcher = NAMESPACE.matcher(withoutComments(source));
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    /**
     * The text of a Soy file without its comments, read in source order, so that whichever comment opens first
     * decides how far it runs: a block comment, from slash-star to star-slash, documentation comments included, and
     * a line comment, {@code //} at the start of a line or after white space, to the end of the line. A slash-star
     * inside a line comment opens no block comment. A comment leaves a space, and a line comment its line break.
     *
     * @param source The text of a Soy file
     * @return The text without comments
     */
    private static String withoutComments(String source) {
        StringBuilder code = new StringBuilder(source.length());
        int i = 0;
        while (i < source.length()) {
            int end = commentEnd(source, i);
            if (end < 0) {
                code.append(source.charAt(i));
                i++;
            } else {
                code.append(' ');
                i = end;
            }
        }
        return code.toString();
    }

    /**
     * @param source The text of a Soy file
     * @param start A position in it, outside any comment
     * @return Where the comment opening at the position ends, past a block comment and before the line break of a
     * line comment, or -1 when none opens there
     */
    private static int commentEnd(String source, int start) {
        if (source.startsWith("/*", start)) {
            int end = source.indexOf("*/", start + 2);
            return end < 0 ? source.length() : end + 2;
        }
        boolean lineStart = start == 0 || Character.isWhitespace(source.charAt(start - 1));
        if (lineStart && source.startsWith("//", start)) {
            int end = source.indexOf('\n', start);
            return end < 0 ? source.length() : end;
        }
        return -1;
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
     * failed, with the namespaces of the file set that failed.
     *
     * @param templates The templates
     * @param failure The failure, if any
     * @param failedNamespaces The namespaces of the file set that failed, or none
     * @param foundNamespaces The namespaces of the views a lookup found in the templates: a compilation that fails
     * keeps those of the last that compiled, whose templates it keeps, and one that compiles starts with none, since
     * its namespaces may not be those of the last
     */
    private record Compilation(SoySauce templates, @Nullable ViewRenderingException failure, Set<String> failedNamespaces,
                               Set<String> foundNamespaces) {

        /**
         * @param templates The templates that compiled
         * @return Their compilation, whose views no lookup found yet
         */
        static Compilation compiled(SoySauce templates) {
            return new Compilation(templates, null, Set.of(), ConcurrentHashMap.newKeySet());
        }
    }
}
