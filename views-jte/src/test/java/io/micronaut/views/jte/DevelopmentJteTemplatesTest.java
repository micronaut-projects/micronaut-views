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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
    void aPlainRendererWithoutSourceRootsRendersThePrecompiledTemplates() {
        JteViewsRendererConfigurationProperties jte = new JteViewsRendererConfigurationProperties();
        DevelopmentPlainJteViewsRenderer<Object> renderer = new DevelopmentPlainJteViewsRenderer<>(
            new ViewsConfigurationProperties(), jte, ViewsSourceRoots.none(), null);

        assertNull(renderer.templates());
        assertEquals(DevelopmentJteTemplates.WATCHED_EXTENSIONS, renderer.extensions());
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
