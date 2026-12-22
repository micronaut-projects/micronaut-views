package io.micronaut.views.jte;

import gg.jte.CodeResolver;
import gg.jte.ContentType;
import io.micronaut.context.reload.ResourceKind;
import io.micronaut.context.watch.ResourceChange;
import io.micronaut.core.io.Writable;
import io.micronaut.views.ViewsConfigurationProperties;
import io.micronaut.views.ViewsSourceRoots;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DevelopmentJteTemplatesTest {

    @TempDir
    Path project;

    @TempDir
    Path classes;

    @Test
    void thereIsNoDynamicSourceDirectoryWithoutASourceDirectory() {
        assertEquals(Optional.empty(), DevelopmentJteTemplates.findSourceDirectory(project.resolve("src"), "views"));
    }

    @Test
    void theViewsFolderOfTheOneResourcesDirectoryThatHasItIsTheDynamicSourceDirectory() throws IOException {
        Path src = project.resolve("src");
        Path views = Files.createDirectories(src.resolve("main/resources/views"));
        Files.createDirectories(src.resolve("test/resources"));

        assertEquals(Optional.of(views), DevelopmentJteTemplates.findSourceDirectory(src, "views"));
    }

    @Test
    void theOneJteDirectoryIsTheDynamicSourceDirectoryWhenNoResourcesDirectoryHasTheViewsFolder() throws IOException {
        Path src = project.resolve("src");
        Files.createDirectories(src.resolve("main/resources"));
        Path jte = Files.createDirectories(src.resolve("main/jte"));

        assertEquals(Optional.of(jte), DevelopmentJteTemplates.findSourceDirectory(src, "views"));
    }

    @Test
    void twoResourcesDirectoriesWithTheViewsFolderAreAmbiguousAndTheJteDirectoryIsUsed() throws IOException {
        Path src = project.resolve("src");
        Files.createDirectories(src.resolve("main/resources/views"));
        Files.createDirectories(src.resolve("test/resources/views"));
        Path jte = Files.createDirectories(src.resolve("main/jte"));

        assertEquals(Optional.of(jte), DevelopmentJteTemplates.findSourceDirectory(src, "views"));
    }

    @Test
    void twoJteDirectoriesAreAmbiguous() throws IOException {
        Path src = project.resolve("src");
        Files.createDirectories(src.resolve("main/jte"));
        Files.createDirectories(src.resolve("test/jte"));

        assertEquals(Optional.empty(), DevelopmentJteTemplates.findSourceDirectory(src, "views"));
    }

    @Test
    void filesNamedAsTheConventionalDirectoriesAreNotDirectories() throws IOException {
        Path src = Files.createDirectories(project.resolve("src/main"));
        Files.writeString(src.resolve("resources"), "");
        Files.writeString(src.resolve("jte"), "");

        assertEquals(Optional.empty(), DevelopmentJteTemplates.findSourceDirectory(project.resolve("src"), "views"));
    }

    @Test
    void theTemplatesOfAnExplicitDynamicSourcePathAreCompiledAndTheOthersArePrecompiled() throws IOException {
        Path dynamic = Files.createDirectories(project.resolve("templates"));
        Files.writeString(dynamic.resolve("page.jte"), "<p>dynamic</p>");
        JteViewsRendererConfigurationProperties jte = new JteViewsRendererConfigurationProperties();
        jte.setDynamicSourcePath(dynamic.toString());

        DevelopmentJteTemplates templates = new DevelopmentJteTemplates(new ViewsConfigurationProperties(), jte,
            ContentType.Plain, classes, roots(project.resolve("roots")), null);

        assertTrue(templates.exists("page"));
        assertEquals("<p>dynamic</p>", write(templates.render("page", Map.of(), output -> output)));
        assertFalse(templates.exists("missing"));
        // a template no source has is left to the precompiled templates, which report it when it is written
        assertThrows(RuntimeException.class, () -> write(templates.render("missing", Map.of(), output -> output)));
    }

    @Test
    void aPlainRendererWithoutSourceRootsRendersThePrecompiledTemplates() throws IOException {
        JteViewsRendererConfigurationProperties jte = new JteViewsRendererConfigurationProperties();
        DevelopmentPlainJteViewsRenderer<Object> renderer = new DevelopmentPlainJteViewsRenderer<>(
            new ViewsConfigurationProperties(), jte, ViewsSourceRoots.none(), null);

        assertNull(renderer.templates());
        assertEquals(DevelopmentJteTemplates.WATCHED_EXTENSIONS, renderer.extensions());
        // a precompiled template of the test fixtures
        assertTrue(renderer.exists("tim"));
        assertEquals("username: <span>sdelamo</span>", write(renderer.render("tim", Map.of("username", "sdelamo"), null)));
        assertFalse(renderer.exists("missing"));
        // without source roots there is nothing to compile again
        renderer.reload(new ResourceChange(ResourceKind.VIEWS, List.of(), List.of(), List.of(), false));
        assertThrows(RuntimeException.class, () -> write(renderer.render("missing", null, null)));
    }

    @Test
    void aPlainRendererWithSourceRootsRendersTheirTemplates() throws IOException {
        Path root = Files.createDirectories(project.resolve("roots"));
        Path page = Files.writeString(root.resolve("plain.jte"), "@param String name\nplain ${name}");
        JteViewsRendererConfigurationProperties jte = new JteViewsRendererConfigurationProperties();
        jte.setDynamicPath(classes.toString());
        DevelopmentPlainJteViewsRenderer<Map<String, Object>> renderer = new DevelopmentPlainJteViewsRenderer<>(
            new ViewsConfigurationProperties(), jte, roots(root), null);

        assertTrue(renderer.exists("plain"));
        Map<String, Object> model = new HashMap<>();
        model.put("name", "one");
        assertEquals("plain one", write(renderer.render("plain", model, null)));

        Files.writeString(page, "@param String name\nedited ${name}");
        renderer.reload(new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(page), List.of(), false));
        assertEquals("edited one", write(renderer.render("plain", model, null)));
    }

    @Test
    void theCodeResolverReadsTheSourceRootsThenTheDynamicSourceThenTheClassPath() throws IOException {
        Path root = Files.createDirectories(project.resolve("roots"));
        Files.writeString(root.resolve("root.jte"), "root");
        Path dynamic = Files.createDirectories(project.resolve("dynamic"));
        Files.writeString(dynamic.resolve("dynamic.jte"), "dynamic");
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(roots(root), dynamic, classPath(Map.of("classpath.jte", "classpath")));

        assertEquals("root", resolver.resolve("root.jte"));
        assertEquals("dynamic", resolver.resolve("dynamic.jte"));
        assertEquals("classpath", resolver.resolve("classpath.jte"));
        assertNull(resolver.resolve("missing.jte"));
        assertTrue(resolver.exists("root.jte"));
        assertTrue(resolver.exists("dynamic.jte"));
        assertTrue(resolver.exists("classpath.jte"));
        assertFalse(resolver.exists("missing.jte"));
        assertTrue(resolver.isSource("dynamic.jte"));
        assertFalse(resolver.isSource("classpath.jte"));
        // the class path follows the class reload: its templates keep their stamp until a change reports them
        assertEquals(0L, resolver.getLastModified("classpath.jte"));
        assertTrue(resolver.getLastModified("dynamic.jte") > 0);
    }

    @Test
    void theCodeResolverReportsATemplateOfTheSourceRootsItCannotRead() throws IOException {
        Path root = Files.createDirectories(project.resolve("roots"));
        // a directory named as a template is found by name, and cannot be read as one
        Files.createDirectories(root.resolve("folder.jte"));
        ViewsSourceRoots roots = new ViewsSourceRoots() {
            @Override
            public boolean isEnabled() {
                return true;
            }

            @Override
            public List<Path> roots() {
                return List.of(root);
            }

            @Override
            public Optional<Path> resolve(String viewName, @Nullable String extension) {
                return Optional.of(root.resolve(viewName));
            }
        };
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(roots, null, classPath(Map.of()));

        assertThrows(UncheckedIOException.class, () -> resolver.resolve("folder.jte"));
    }

    @Test
    void aFileNamedAsTheViewsFolderIsNoSourceDirectoryAndTheJteDirectoryIsUsed() throws IOException {
        Path src = project.resolve("src");
        Files.createDirectories(src.resolve("main/resources"));
        Files.writeString(src.resolve("main/resources/views"), "");
        Path jte = Files.createDirectories(src.resolve("main/jte"));

        assertEquals(Optional.of(jte), DevelopmentJteTemplates.findSourceDirectory(src, "views/"));
    }

    @Test
    void theViewsFolderIsTheRootOfTheClassPathResolverWithoutItsSlashes() {
        assertEquals("views", DevelopmentJteTemplates.resourceRoot("views/"));
        assertEquals("views", DevelopmentJteTemplates.resourceRoot("/views/"));
        assertEquals("templates/views", DevelopmentJteTemplates.resourceRoot("templates/views/"));
        assertEquals("", DevelopmentJteTemplates.resourceRoot("/"));
    }

    @Test
    void aTemplateOnlyInAJarOfTheClassPathIsCompiledFromThere() throws IOException {
        Path jar = project.resolve("templates.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("views/jarpage.jte"));
            out.write("from the jar".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, getClass().getClassLoader())) {
            // the default views folder, views/
            DevelopmentJteTemplates templates = new DevelopmentJteTemplates(new ViewsConfigurationProperties(),
                new JteViewsRendererConfigurationProperties(), ContentType.Plain, classes,
                roots(Files.createDirectories(project.resolve("roots"))), loader);

            assertTrue(templates.exists("jarpage"));
            assertEquals("from the jar", write(templates.render("jarpage", Map.of(), output -> output)));
        }
    }

    @Test
    void thePrecompiledTemplatesAreLoadedThroughTheApplicationsClassLoader() throws IOException {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        DevelopmentJteTemplates templates;
        // the thread creating the templates has a context class loader that does not see the application's classes
        thread.setContextClassLoader(ClassLoader.getPlatformClassLoader());
        try {
            templates = new DevelopmentJteTemplates(new ViewsConfigurationProperties(), new JteViewsRendererConfigurationProperties(),
                // the templates of the test fixtures are precompiled as HTML
                ContentType.Html, classes, roots(Files.createDirectories(project.resolve("roots"))), getClass().getClassLoader());
        } finally {
            thread.setContextClassLoader(previous);
        }

        assertEquals("username: <span>sdelamo</span>", write(templates.render("tim", Map.of("username", "sdelamo"), output -> output)));
        // rendered from its precompiled class: nothing was compiled at runtime
        try (Stream<Path> files = Files.walk(classes)) {
            assertEquals(List.of(), files.filter(Files::isRegularFile).toList());
        }
    }

    @Test
    void theDynamicSourceIsNeverReadAboveItsDirectory() throws IOException {
        Path dynamic = Files.createDirectories(project.resolve("dynamic"));
        Files.writeString(project.resolve("secret.jte"), "secret");
        Path root = Files.createDirectories(project.resolve("roots"));
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(roots(root), dynamic, classPath(Map.of("../secret.jte", "secret")));

        assertFalse(resolver.exists("../secret.jte"));
        assertFalse(resolver.isSource("../secret.jte"));
        assertNull(resolver.resolve("../secret.jte"));
        assertEquals(0L, resolver.getLastModified("../secret.jte"));
    }

    @Test
    void aTemplateOfTheDynamicSourceFollowsItsFileOnceAWatchedOverrideOfItWent() throws IOException {
        Path root = Files.createDirectories(project.resolve("roots"));
        Path dynamic = Files.createDirectories(project.resolve("dynamic"));
        Path override = Files.writeString(root.resolve("page.jte"), "override");
        Path fallback = Files.writeString(dynamic.resolve("page.jte"), "fallback one");
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(roots(root), dynamic, classPath(Map.of()));
        resolver.changed(new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(override), List.of(), false));
        long overridden = resolver.getLastModified("page.jte");
        assertEquals("override", resolver.resolve("page.jte"));

        Files.delete(override);
        resolver.changed(new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(), List.of(override), false));
        long removed = resolver.getLastModified("page.jte");
        assertTrue(removed > overridden);
        assertEquals("fallback one", resolver.resolve("page.jte"));
        // unchanged while the file is
        assertEquals(removed, resolver.getLastModified("page.jte"));

        for (int edit = 2; edit <= 3; edit++) {
            long before = resolver.getLastModified("page.jte");
            Files.writeString(fallback, "fallback " + edit);
            Files.setLastModifiedTime(fallback, FileTime.fromMillis(System.currentTimeMillis() + edit * 10_000L));
            // the edit is seen once SourceTemplates refreshes the times, under the write lock, before it compiles
            assertEquals(before, resolver.getLastModified("page.jte"));
            assertTrue(resolver.fileTimesChanged());
            resolver.refreshFileTimes();
            assertTrue(resolver.getLastModified("page.jte") > before, "edit " + edit + " is compiled again");
            assertEquals("fallback " + edit, resolver.resolve("page.jte"));
        }
    }

    @Test
    void aTemplateIsCompiledAgainEachTimeTheSourceItIsReadFromChanges() throws IOException {
        Path root = Files.createDirectories(project.resolve("roots"));
        Path dynamic = Files.createDirectories(project.resolve("dynamic"));
        Path override = Files.writeString(root.resolve("page.jte"), "override");
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(roots(root), dynamic, classPath(Map.of("page.jte", "classpath")));
        resolver.changed(new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(override), List.of(), false));
        long overridden = resolver.getLastModified("page.jte");

        // the override goes: the class path is read
        Files.delete(override);
        resolver.changed(new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(), List.of(override), false));
        long fallback = resolver.getLastModified("page.jte");
        assertTrue(fallback > overridden);
        assertEquals("classpath", resolver.resolve("page.jte"));
        assertEquals(fallback, resolver.getLastModified("page.jte"));

        // the unwatched dynamic source gains it, at a time before any stamp: jte sees it once the times are refreshed,
        // as a render does before it compiles, and never in between, as within a render; then it is read from there,
        // and compiled again
        Path added = Files.writeString(dynamic.resolve("page.jte"), "dynamic");
        Files.setLastModifiedTime(added, FileTime.fromMillis(1_000L));
        assertTrue(resolver.fileTimesChanged());
        assertEquals(fallback, resolver.getLastModified("page.jte"));
        // the source agrees with the time until then
        assertEquals("classpath", resolver.resolve("page.jte"));
        resolver.refreshFileTimes();
        long fromDynamic = resolver.getLastModified("page.jte");
        assertTrue(fromDynamic > fallback);
        assertEquals("dynamic", resolver.resolve("page.jte"));
        assertEquals(fromDynamic, resolver.getLastModified("page.jte"));

        // and it goes again: back to the class path, compiled again, as of the next refresh
        Files.delete(added);
        assertTrue(resolver.fileTimesChanged());
        assertEquals(fromDynamic, resolver.getLastModified("page.jte"));
        resolver.refreshFileTimes();
        assertTrue(resolver.getLastModified("page.jte") > fromDynamic);
        assertEquals("classpath", resolver.resolve("page.jte"));
    }

    @Test
    void aTemplateIsRenderedFromTheOverrideThenTheClassPathThenTheDynamicSourceThatGainsIt() throws IOException {
        Path jar = project.resolve("templates.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("views/jarpage.jte"));
            out.write("from the jar".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }
        Path root = Files.createDirectories(project.resolve("roots"));
        Path dynamic = Files.createDirectories(project.resolve("dynamic"));
        JteViewsRendererConfigurationProperties jte = new JteViewsRendererConfigurationProperties();
        jte.setDynamicSourcePath(dynamic.toString());
        try (URLClassLoader loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, getClass().getClassLoader())) {
            DevelopmentJteTemplates templates = new DevelopmentJteTemplates(new ViewsConfigurationProperties(), jte,
                ContentType.Plain, classes, roots(root), loader);

            // the watched override
            Path override = Files.writeString(root.resolve("jarpage.jte"), "from the override");
            templates.changed(new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(override), List.of(), false));
            assertEquals("from the override", write(templates.render("jarpage", Map.of(), output -> output)));

            // the override goes: the class path's template is compiled
            Files.delete(override);
            templates.changed(new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(), List.of(override), false));
            assertEquals("from the jar", write(templates.render("jarpage", Map.of(), output -> output)));

            // the unwatched dynamic source gains it, at a time before any stamp
            Path added = Files.writeString(dynamic.resolve("jarpage.jte"), "from the dynamic source");
            Files.setLastModifiedTime(added, FileTime.fromMillis(1_000L));
            assertEquals("from the dynamic source", write(templates.render("jarpage", Map.of(), output -> output)));
        }
    }

    private static String write(Writable writable) throws IOException {
        StringWriter writer = new StringWriter();
        writable.writeTo(writer);
        return writer.toString().trim();
    }

    private static CodeResolver classPath(Map<String, String> templates) {
        return new CodeResolver() {
            @Override
            public @Nullable String resolve(String name) {
                return templates.get(name);
            }

            @Override
            public long getLastModified(String name) {
                return 0L;
            }

            @Override
            public boolean exists(String name) {
                return templates.containsKey(name);
            }
        };
    }

    private static ViewsSourceRoots roots(Path root) {
        return new ViewsSourceRoots() {
            @Override
            public boolean isEnabled() {
                return true;
            }

            @Override
            public List<Path> roots() {
                return List.of(root);
            }

            @Override
            public Optional<Path> resolve(String viewName, @Nullable String extension) {
                String name = extension == null ? viewName : viewName + "." + extension;
                Path file = root.resolve(name);
                return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
            }
        };
    }
}
