package io.micronaut.views.rocker;

import com.fizzed.rocker.RockerModel;
import io.micronaut.views.ViewsSourceRoots;
import io.micronaut.views.exceptions.ViewRenderingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RockerSourceCompilerTest {

    private static final String PAGE = "views/page.rocker.html";

    @TempDir
    Path root;

    @Test
    void repeatedTemplateEditsDeleteTheCompilationsNoModelUsesAndKeepTheOneInUse() throws IOException {
        Path page = root.resolve("page.rocker.html");
        Files.writeString(page, "<p>edit 0</p>\n");
        Path workDirectory;
        try (RockerSourceCompiler compiler = new RockerSourceCompiler("views/", sourceRoots(root), getClass().getClassLoader())) {
            // a model of the first compilation is still in use, as one rendering while the template is edited
            RockerModel inUse = compiler.model(PAGE).orElseThrow();
            workDirectory = compiler.workDirectory();
            assertNotNull(workDirectory);
            Path firstCompilation = workDirectory.resolve("1");

            // compilations 2 to 6, each retiring the one before
            for (int edit = 1; edit <= 5; edit++) {
                assertEquals("<p>edit " + edit + "</p>", render(compiler, page, edit));
            }
            // a compilation that fails, 7, loads nothing from its directory: it is deleted as soon as it is replaced
            Files.writeString(page, "@args (String name)\n<p>@name.noSuchMethod()</p>\n");
            compiler.invalidate(List.of());
            assertThrows(ViewRenderingException.class, () -> compiler.model(PAGE));
            Path failedCompilation = workDirectory.resolve("7");
            assertTrue(Files.isDirectory(failedCompilation));
            assertEquals("<p>edit 6</p>", render(compiler, page, 6));
            assertFalse(Files.exists(failedCompilation), "the failed compilation is deleted once replaced");

            // the loaders of the compilations no model uses are collected, as they may be at any time: rather than
            // wait for a collection, which an explicit GC only hints at, they are reported collected. The loader of
            // the first is never, its model being in use. A lookup with no further edit deletes their directories.
            for (int compilation = 2; compilation <= 6; compilation++) {
                compiler.retiredLoaderCollected(workDirectory.resolve(Integer.toString(compilation)));
            }
            compiler.model(PAGE).orElseThrow();
            assertEquals(List.of("1", "8"), compilations(workDirectory),
                "the compilation of the model in use and the current one are kept");
            assertTrue(Files.isDirectory(firstCompilation));
            assertEquals("<p>edit 0</p>", inUse.render().toString().trim());
        }
        assertFalse(Files.exists(workDirectory), "closing deletes every compilation");
    }

    private static String render(RockerSourceCompiler compiler, Path page, int edit) throws IOException {
        Files.writeString(page, "<p>edit " + edit + "</p>\n");
        compiler.invalidate(List.of());
        return compiler.model(PAGE).orElseThrow().render().toString().trim();
    }

    private static List<String> compilations(Path workDirectory) throws IOException {
        try (Stream<Path> files = Files.list(workDirectory)) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    private static ViewsSourceRoots sourceRoots(Path root) {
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
            public Optional<Path> resolve(String viewName, String extension) {
                Path file = root.resolve(viewName);
                return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
            }
        };
    }
}
