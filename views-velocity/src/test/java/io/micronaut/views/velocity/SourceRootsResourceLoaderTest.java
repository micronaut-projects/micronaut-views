package io.micronaut.views.velocity;

import io.micronaut.views.ViewsSourceRoots;
import org.apache.velocity.Template;
import org.apache.velocity.exception.ResourceNotFoundException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Reader;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SourceRootsResourceLoaderTest {

    @TempDir
    Path root;

    @TempDir
    Path classPath;

    @Test
    void aTemplateOfTheSourceRootsIsReadFromThere() throws IOException {
        Files.writeString(root.resolve("page.vm"), "source");
        Files.createDirectories(classPath.resolve("views"));
        Files.writeString(classPath.resolve("views/page.vm"), "class path");
        try (URLClassLoader classLoader = classLoader()) {
            SourceRootsResourceLoader loader = new SourceRootsResourceLoader("views", roots(root, false), classLoader);

            assertEquals("source", read(loader.getResourceReader("views/page.vm", "UTF-8")));
            assertEquals("source", read(loader.getResourceReader("/views/page.vm", "UTF-8")));
            assertTrue(loader.resourceExists("views/page.vm"));
        }
    }

    @Test
    void aTemplateTheSourceRootsDoNotHaveIsReadFromTheClassPath() throws IOException {
        Files.createDirectories(classPath.resolve("views"));
        Files.writeString(classPath.resolve("views/page.vm"), "class path");
        Files.writeString(classPath.resolve("other.vm"), "outside");
        try (URLClassLoader classLoader = classLoader()) {
            SourceRootsResourceLoader loader = new SourceRootsResourceLoader("views", roots(root, false), classLoader);

            assertEquals("class path", read(loader.getResourceReader("views/page.vm", "UTF-8")));
            assertEquals("class path", read(loader.getResourceReader("/views/page.vm", "UTF-8")));
            // a template outside the views folder is never one of the source roots
            assertEquals("outside", read(loader.getResourceReader("other.vm", "UTF-8")));
            assertTrue(loader.resourceExists("views/page.vm"));
            assertTrue(loader.resourceExists("other.vm"));
            assertEquals(0L, loader.getLastModified(template("views/page.vm", 0L)));
        }
    }

    @Test
    void aTemplateNoneHasIsNotFound() throws IOException {
        try (URLClassLoader classLoader = classLoader()) {
            SourceRootsResourceLoader loader = new SourceRootsResourceLoader("views", roots(root, false), classLoader);

            ResourceNotFoundException e = assertThrows(ResourceNotFoundException.class,
                () -> loader.getResourceReader("views/missing.vm", "UTF-8"));
            assertEquals("Template not found: views/missing.vm", e.getMessage());
            assertFalse(loader.resourceExists("views/missing.vm"));
            assertFalse(loader.resourceExists("missing.vm"));
        }
    }

    @Test
    void aTemplateOfTheSourceRootsThatCannotBeReadIsNotFound() throws IOException {
        try (URLClassLoader classLoader = classLoader()) {
            // the source roots name a file that went before it is read
            SourceRootsResourceLoader loader = new SourceRootsResourceLoader("views", roots(root, true), classLoader);

            ResourceNotFoundException e = assertThrows(ResourceNotFoundException.class,
                () -> loader.getResourceReader("views/gone.vm", "UTF-8"));
            assertEquals("Could not read template views/gone.vm", e.getMessage());
            assertInstanceOf(IOException.class, e.getCause());
            assertEquals(0L, loader.getLastModified(template("views/gone.vm", 0L)));
        }
    }

    @Test
    void aTemplateOfTheSourceRootsIsModifiedWhenItsFileTimeIsNotTheOneItWasLoadedWith() throws IOException {
        Path page = Files.writeString(root.resolve("page.vm"), "source");
        long time = Files.getLastModifiedTime(page).toMillis();
        try (URLClassLoader classLoader = classLoader()) {
            SourceRootsResourceLoader loader = new SourceRootsResourceLoader("views", roots(root, false), classLoader);

            assertEquals(time, loader.getLastModified(template("views/page.vm", time)));
            assertFalse(loader.isSourceModified(template("views/page.vm", time)));
            assertTrue(loader.isSourceModified(template("views/page.vm", time - 1000)));
        }
    }

    private URLClassLoader classLoader() throws IOException {
        return new URLClassLoader(new URL[] {classPath.toUri().toURL()}, null);
    }

    private static Template template(String name, long lastModified) {
        Template template = new Template();
        template.setName(name);
        template.setLastModified(lastModified);
        return template;
    }

    private static String read(Reader reader) throws IOException {
        try (reader) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[256];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                text.append(buffer, 0, read);
            }
            return text.toString();
        }
    }

    @Test
    void aTemplateOfTheSourceRootsIsReadFromThereWhenTheViewsFolderIsTheRoot() throws IOException {
        Files.writeString(root.resolve("page.vm"), "source");
        try (URLClassLoader classLoader = classLoader()) {
            SourceRootsResourceLoader loader = new SourceRootsResourceLoader("/", roots(root, false), classLoader);

            assertEquals("source", read(loader.getResourceReader("/page.vm", "UTF-8")));
            assertEquals("source", read(loader.getResourceReader("page.vm", "UTF-8")));
            assertTrue(loader.resourceExists("/page.vm"));
        }
    }

    @Test
    void theViewsFolderIsThePrefixOfItsTemplateNames() throws IOException {
        assertEquals("", SourceRootsResourceLoader.prefix("/"));
        assertEquals("", SourceRootsResourceLoader.prefix(""));
        assertEquals("views/", SourceRootsResourceLoader.prefix("views"));
        assertEquals("views/", SourceRootsResourceLoader.prefix("/views/"));
        assertEquals("app/views/", SourceRootsResourceLoader.prefix("app/views"));
        // a sibling folder whose name starts with the views folder's is not the views folder
        Files.writeString(root.resolve("page.vm"), "source");
        try (URLClassLoader classLoader = classLoader()) {
            SourceRootsResourceLoader loader = new SourceRootsResourceLoader("views", roots(root, false), classLoader);
            assertFalse(loader.resourceExists("viewsother/page.vm"));
        }
    }

    /**
     * @param root The source root
     * @param anyName Whether the roots resolve any name, whether or not the root has the file
     * @return The source roots
     */
    private static ViewsSourceRoots roots(Path root, boolean anyName) {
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
                String name = viewName.startsWith("/") ? viewName.substring(1) : viewName;
                Path file = root.resolve(extension == null ? name : name + "." + extension);
                return anyName || Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
            }
        };
    }
}
