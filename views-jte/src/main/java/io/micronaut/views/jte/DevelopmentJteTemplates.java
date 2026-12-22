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

import gg.jte.CodeResolver;
import gg.jte.ContentType;
import gg.jte.TemplateEngine;
import gg.jte.TemplateOutput;
import gg.jte.resolve.ResourceCodeResolver;
import io.micronaut.context.watch.ResourceChange;
import io.micronaut.core.annotation.Internal;
import io.micronaut.core.io.Writable;
import io.micronaut.views.ViewUtils;
import io.micronaut.views.ViewsConfiguration;
import io.micronaut.views.ViewsSourceRoots;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * The JTE templates of development mode, for the development renderers. Templates found under the
 * {@link ViewsSourceRoots views source roots} are compiled from there at runtime, and compiled again on the next
 * render after a change reports them. Templates that are not in the source roots are rendered from their precompiled
 * classes, which follow the class reload, or compiled from the class path when there are none.
 *
 * @author graemerocher
 * @since 6.4.0
 */
@Internal
final class DevelopmentJteTemplates {

    /**
     * The extensions of jte templates, which a change of compiles them again.
     */
    static final Set<String> WATCHED_EXTENSIONS = Set.of("jte", "kte");

    private static final Logger LOGGER = LoggerFactory.getLogger(DevelopmentJteTemplates.class);
    private static final List<String> EXTENSIONS = List.of(".jte", ".kte");

    private final TemplateEngine precompiled;
    private final SourceTemplates sourceTemplates;
    private final Path ownClassDirectory;

    /**
     * @param viewsConfiguration Views configuration
     * @param jteViewsRendererConfiguration JTE specific configuration
     * @param contentType JTE content type of the renderer
     * @param classDirectory Under which each engine generates the source and class files of the templates it compiles at runtime, in a directory of its own
     * @param sourceRoots The views source roots, enabled
     * @param classLoader The application's class loader, which templates compiled at runtime and the class path of
     *                    their compilation come from; null for the default
     */
    @SuppressWarnings("deprecation")
    DevelopmentJteTemplates(ViewsConfiguration viewsConfiguration,
                            JteViewsRendererConfiguration jteViewsRendererConfiguration,
                            ContentType contentType,
                            Path classDirectory,
                            ViewsSourceRoots sourceRoots,
                            @Nullable ClassLoader classLoader) {
        String folder = viewsConfiguration.getFolder();
        // the deprecated dynamic settings only add their source directory after the roots
        Path dynamicSource = jteViewsRendererConfiguration.isDynamic() || jteViewsRendererConfiguration.getDynamicSourcePath() != null
            ? findDynamicSourceDirectory(jteViewsRendererConfiguration, folder).orElse(null)
            : null;
        // jte separates the root from the template name itself: views/ would look up views//home.jte, which a jar does
        // not have
        String root = resourceRoot(folder);
        CodeResolver classPath = classLoader != null ? new ResourceCodeResolver(root, classLoader) : new ResourceCodeResolver(root);
        SourceRootsCodeResolver sourceResolver = new SourceRootsCodeResolver(sourceRoots, dynamicSource, classPath);
        // every engine compiles into a directory of its own: two contexts alive at once, as across a restart, or two
        // that share the dynamic path, never write the class files the other loads
        ownClassDirectory = ownDirectory(classDirectory);
        TemplateEngine sourceEngine = classLoader != null
            ? TemplateEngine.create(sourceResolver, ownClassDirectory, contentType, classLoader)
            : TemplateEngine.create(sourceResolver, ownClassDirectory, contentType);
        sourceEngine.setBinaryStaticContent(jteViewsRendererConfiguration.isBinaryStaticContent());
        sourceTemplates = new SourceTemplates(sourceEngine, sourceResolver);
        LOGGER.info("Development mode: compiling the views of the source roots at runtime into {}, and using the precompiled views otherwise.", ownClassDirectory);
        precompiled = createPrecompiled(contentType, classLoader);
    }

    /**
     * @return The directory the templates compiled at runtime are generated into, which no other engine uses
     */
    Path classDirectory() {
        return ownClassDirectory;
    }

    /**
     * Deletes the class directory of the engine, once the renderer is done with it, and once a render under way ends.
     */
    void close() {
        sourceTemplates.close(this::deleteClassDirectory);
    }

    private void deleteClassDirectory() {
        try (Stream<Path> files = Files.walk(ownClassDirectory)) {
            // the deepest first, so that each directory is empty when it is deleted
            files.sorted(Comparator.reverseOrder()).forEach(DevelopmentJteTemplates::deleteQuietly);
        } catch (IOException | UncheckedIOException e) {
            LOGGER.debug("Could not delete the class directory {} of the development templates", ownClassDirectory, e);
        }
    }

    /**
     * @param parent The class directory configured, such as {@code build/jte-classes/html}
     * @return A new directory under it, for one engine
     */
    static Path ownDirectory(Path parent) {
        try {
            Files.createDirectories(parent);
            return Files.createTempDirectory(parent, "context-");
        } catch (IOException e) {
            throw new UncheckedIOException("Could not create a class directory for the development templates under " + parent, e);
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LOGGER.debug("Could not delete {}", file, e);
        }
    }

    /**
     * The engine of the precompiled templates, which loads them through the application's class loader. jte loads
     * precompiled templates through the context class loader of the thread that creates the engine, whatever loader
     * it is given, so the application's is made the context class loader while the engine is created.
     *
     * @param contentType The content type
     * @param classLoader The application's class loader, or null for the context class loader
     * @return The engine
     */
    private static TemplateEngine createPrecompiled(ContentType contentType, @Nullable ClassLoader classLoader) {
        if (classLoader == null) {
            return TemplateEngine.createPrecompiled(contentType);
        }
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(classLoader);
        try {
            return TemplateEngine.createPrecompiled(contentType);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    /**
     * @param folder The views folder, such as {@code views/} or {@code /views}
     * @return The folder without a slash at either end, such as {@code views}, the root of a {@link ResourceCodeResolver}
     */
    static String resourceRoot(String folder) {
        String root = folder.replace('\\', '/');
        while (root.startsWith("/")) {
            root = root.substring(1);
        }
        while (root.endsWith("/")) {
            root = root.substring(0, root.length() - 1);
        }
        return root;
    }

    /**
     * @param viewName The view name
     * @param model The model
     * @param outputDecorator Decorates the output of the renderer
     * @return The template, from the source roots or precompiled
     */
    Writable render(String viewName, Map<String, Object> model, UnaryOperator<TemplateOutput> outputDecorator) {
        for (String extension : EXTENSIONS) {
            String name = viewName(viewName, extension);
            SourceTemplates source = sourceFor(name);
            if (source == null) {
                if (precompiled.hasTemplate(name)) {
                    return new JteWritable(precompiled, name, model, outputDecorator);
                }
            } else if (source.hasTemplate(name)) {
                return new SourceTemplatesWritable(source, name, model, outputDecorator);
            }
        }
        return new JteWritable(precompiled, null, model, outputDecorator);
    }

    /**
     * @param viewName The view name
     * @return Whether a template of the source roots or a precompiled one has the view
     */
    boolean exists(String viewName) {
        for (String extension : EXTENSIONS) {
            String name = viewName(viewName, extension);
            SourceTemplates source = sourceFor(name);
            if (source == null ? precompiled.hasTemplate(name) : source.hasTemplate(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Has the templates the change reports, and those that use them, compiled again on their next render.
     * Precompiled templates are classes, and follow the class reload instead.
     *
     * @param change The templates that changed or went
     */
    void changed(ResourceChange change) {
        sourceTemplates.changed(change);
    }

    private @Nullable SourceTemplates sourceFor(String name) {
        // a template of the source roots is compiled from source, any other is precompiled if it can be
        if (sourceTemplates.isSource(name) || !precompiled.hasTemplate(name)) {
            return sourceTemplates;
        }
        return null;
    }

    private static String viewName(String name, String extension) {
        return ViewUtils.normalizeFile(name, extension) + extension;
    }

    @SuppressWarnings("deprecation")
    private static Optional<Path> findDynamicSourceDirectory(JteViewsRendererConfiguration jteViewsRendererConfiguration, String folder) {
        if (jteViewsRendererConfiguration.getDynamicSourcePath() != null) {
            // explicit setting - trust it
            return Optional.of(Paths.get(jteViewsRendererConfiguration.getDynamicSourcePath()));
        }
        // do we have a conventional 'src' folder?
        return findSourceDirectory(Paths.get("src"), folder);
    }

    /**
     * The directory of the views under a conventional source directory: the views folder of the one
     * {@code <sourceset>/resources} directory that has it, as micronaut-views lays them out, or else the one
     * {@code <sourceset>/jte} directory, as JTE does.
     *
     * @param src The source directory, such as {@code src}
     * @param folder The views folder
     * @return The directory, if exactly one matches
     */
    static Optional<Path> findSourceDirectory(Path src, String folder) {
        if (!Files.exists(src)) {
            return Optional.empty();
        }
        try {
            Optional<Path> resources = findSingle(src, "resources", directory -> directory.resolve(folder));
            if (resources.isPresent()) {
                return resources;
            }
            return findSingle(src, "jte", UnaryOperator.identity());
        } catch (IOException e) {
            LOGGER.debug("Could not search for the dynamic views source directory", e);
            return Optional.empty();
        }
    }

    private static Optional<Path> findSingle(Path src, String name, UnaryOperator<Path> mapping) throws IOException {
        try (Stream<Path> search = Files.find(src, 2, (path, attributes) -> path.endsWith(name) && attributes.isDirectory())) {
            // a regular file named as the views folder is no source directory
            List<Path> found = search.map(mapping)
                .filter(Files::isDirectory)
                .toList();
            return found.size() == 1 ? Optional.of(found.get(0)) : Optional.empty();
        }
    }
}
