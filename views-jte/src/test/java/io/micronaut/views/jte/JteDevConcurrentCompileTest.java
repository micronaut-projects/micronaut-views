package io.micronaut.views.jte;

import io.micronaut.context.ApplicationContext;
import io.micronaut.context.DefaultBeanContext;
import io.micronaut.context.env.DevelopmentMode;
import io.micronaut.context.reload.ResourceKind;
import io.micronaut.context.watch.ResourceChange;
import io.micronaut.views.ViewsSourceRoots;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * jte compiles a template on its first render, and again after a change, together with the templates it uses, into
 * one class directory, and loads the classes of the templates it uses lazily while it renders. Concurrent renders
 * of pages that share a layout compile that layout at the same time, and must never load its class while another
 * compilation writes it.
 */
class JteDevConcurrentCompileTest {

    private static final int PAGES = 12;
    private static final int ROUNDS = 10;

    @TempDir
    Path root;

    @TempDir
    Path classes;

    private final List<Path> files = new ArrayList<>();
    private ExecutorService executor;

    @BeforeEach
    void templates() throws IOException {
        files.add(write("race/layout.jte", layout("one")));
        files.add(write("race/header.jte", "@param String title\n<header>${title}</header>"));
        files.add(write("race/footer.jte", "<footer>footer</footer>"));
        for (int i = 0; i < PAGES; i++) {
            files.add(write("race/page" + i + ".jte", """
                @param String name
                @template.race.layout(title = "page%d", content = @`<p>%d ${name}</p>`)""".formatted(i, i)));
        }
        files.add(write("race/outer.jte", "@param Object inner\n<section>$unsafe{inner.toString()}</section>"));
        for (int i = 0; i < PAGES; i++) {
            files.add(write("race/inner" + i + ".jte", "@param int number\n<p>inner ${number}</p>"));
        }
        executor = Executors.newFixedThreadPool(PAGES);
    }

    @AfterEach
    void stop() {
        executor.shutdownNow();
    }

    @Test
    void concurrentFirstRendersOfPagesSharingALayoutAllSucceedAcrossRestarts() throws Exception {
        List<String> failures = new ArrayList<>();
        for (int restart = 0; restart < ROUNDS; restart++) {
            // every restart is a new context, whose renderer compiles into the same class directory
            try (ApplicationContext context = run()) {
                renderAll(renderer(context), "restart " + restart, "one", failures);
            }
        }
        assertEquals(List.of(), failures);
    }

    @Test
    void concurrentRendersAfterAnEditedLayoutAllSucceed() throws Exception {
        List<String> failures = new ArrayList<>();
        try (ApplicationContext context = run()) {
            HtmlJteViewsRenderer<Map<String, Object>> renderer = renderer(context);
            renderAll(renderer, "first", "one", failures);
            for (int edit = 0; edit < ROUNDS; edit++) {
                String marker = "edit" + edit;
                Path layout = write("race/layout.jte", layout(marker));
                ((DefaultBeanContext) context).notifyResourceChange(
                    new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(layout), List.of(), false));
                renderAll(renderer, marker, marker, failures);
            }
        }
        assertEquals(List.of(), failures);
    }

    @Test
    void aTemplateRenderedWithinTheRenderOfAnotherIsCompiledWhileOthersRender() throws Exception {
        try (ApplicationContext context = run()) {
            HtmlJteViewsRenderer<Map<String, Object>> renderer = renderer(context);
            CyclicBarrier start = new CyclicBarrier(PAGES);
            List<Future<String>> renders = new ArrayList<>();
            for (int i = 0; i < PAGES; i++) {
                int number = i;
                // renders a template of its own, not compiled yet, while the outer template renders
                Object inner = new Object() {
                    @Override
                    public String toString() {
                        StringWriter out = new StringWriter();
                        try {
                            renderer.render("race/inner" + number, Map.of("number", number), null).writeTo(out);
                        } catch (IOException e) {
                            throw new UncheckedIOException(e);
                        }
                        return out.toString();
                    }
                };
                renders.add(executor.submit(() -> {
                    start.await();
                    StringWriter out = new StringWriter();
                    renderer.render("race/outer", Map.of("inner", inner), null).writeTo(out);
                    return out.toString();
                }));
            }
            for (int i = 0; i < PAGES; i++) {
                String body = renders.get(i).get(2, TimeUnit.MINUTES);
                assertTrue(body.contains("inner " + i + "</p>"), body);
            }
        }
    }

    @Test
    void aPageCallsTheLayoutItWasCompiledWithAfterANestedRenderDuringWhichTheLayoutChangesItsParameters() throws Exception {
        // the page loads its layout only after the nested render, which also compiles a template of its own
        files.add(write("race/nested.jte", """
            @param Object inner
            $unsafe{inner.toString()}@template.race.layout(title = "nested", content = @`<p>nested</p>`)"""));
        try (ApplicationContext context = run()) {
            HtmlJteViewsRenderer<Map<String, Object>> renderer = renderer(context);
            List<Future<String>> others = new ArrayList<>();
            Object inner = new Object() {
                @Override
                public String toString() {
                    try {
                        // while this page renders, the layout gains a parameter, then a page that uses it compiles
                        others.add(executor.submit(() -> {
                            Path layout = write("race/layout.jte", """
                                @param gg.jte.Content content
                                @param String title
                                @param String subtitle = "sub"
                                <html><head><title>${title} edited</title></head><body>@template.race.header(title = title)${content}@template.race.footer()</body></html>""");
                            ((DefaultBeanContext) context).notifyResourceChange(
                                new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(layout), List.of(), false));
                            return render(renderer, "race/page1", "Sergio");
                        }));
                        Thread.sleep(200);
                        others.add(executor.submit(() -> render(renderer, "race/page0", "Sergio")));
                        Thread.sleep(200);
                        return render(renderer, "race/inner0", Map.of("number", 0));
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(e);
                    }
                }
            };
            String body = render(renderer, "race/nested", Map.of("inner", inner));
            assertTrue(body.contains("<p>inner 0</p>") && body.contains("<title>nested one</title>") && body.contains("<p>nested</p>"), body);
            for (Future<String> other : others) {
                String page = other.get(2, TimeUnit.MINUTES);
                assertTrue(page.contains("<header>page"), page);
            }
            // the edit, which waited for the page, is rendered from then on
            assertTrue(render(renderer, "race/page2", "Sergio").contains("<title>page2 edited</title>"));
        }
    }

    @Test
    void contextsAliveAtTheSameTimeWithTheSameDynamicPathCompileIntoDirectoriesOfTheirOwn() throws Exception {
        List<String> failures = new ArrayList<>();
        try (ApplicationContext first = run(); ApplicationContext second = run()) {
            HtmlJteViewsRenderer<Map<String, Object>> one = renderer(first);
            HtmlJteViewsRenderer<Map<String, Object>> two = renderer(second);
            Path firstDirectory = ((DevelopmentJteViewsRenderer<?>) one).templates().classDirectory();
            Path secondDirectory = ((DevelopmentJteViewsRenderer<?>) two).templates().classDirectory();
            assertNotEquals(firstDirectory, secondDirectory);
            assertTrue(firstDirectory.startsWith(classes) && secondDirectory.startsWith(classes));

            // the first renders of both, at once, compile the same layout
            CyclicBarrier start = new CyclicBarrier(PAGES);
            List<Future<String>> renders = new ArrayList<>();
            for (int i = 0; i < PAGES; i++) {
                HtmlJteViewsRenderer<Map<String, Object>> renderer = i % 2 == 0 ? one : two;
                String view = "race/page" + i;
                renders.add(executor.submit(() -> {
                    start.await();
                    return render(renderer, view, "Sergio");
                }));
            }
            for (int i = 0; i < PAGES; i++) {
                try {
                    String body = renders.get(i).get(2, TimeUnit.MINUTES);
                    assertTrue(body.contains("<title>page" + i + " one</title>") && body.contains("<p>" + i + " Sergio</p>"), body);
                } catch (ExecutionException e) {
                    failures.add("page" + i + ": " + rootCause(e));
                }
            }
            assertEquals(List.of(), failures);

            // a context that closes deletes its directory, and leaves the other's
            first.close();
            assertFalse(Files.exists(firstDirectory));
            assertTrue(Files.isDirectory(secondDirectory));
            assertTrue(render(two, "race/page0", "Sergio").contains("<title>page0 one</title>"));
        }
    }

    @Test
    void theClassDirectoryIsDeletedOnceARenderUnderWayEnds() throws Exception {
        try (ApplicationContext context = run()) {
            HtmlJteViewsRenderer<Map<String, Object>> renderer = renderer(context);
            DevelopmentJteTemplates templates = ((DevelopmentJteViewsRenderer<?>) renderer).templates();
            Path directory = templates.classDirectory();
            List<Future<?>> closes = new ArrayList<>();
            Object inner = new Object() {
                @Override
                public String toString() {
                    closes.add(executor.submit(templates::close));
                    try {
                        Thread.sleep(200);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    // the render is under way: the directory of the classes it loads is still there
                    return Files.isDirectory(directory) ? "present" : "deleted";
                }
            };
            assertTrue(render(renderer, "race/outer", Map.of("inner", inner)).contains("<section>present</section>"));
            closes.get(0).get(2, TimeUnit.MINUTES);
            assertFalse(Files.exists(directory));
        }
    }

    @Test
    void aLookupThatFindsNothingIsNotFollowed(@TempDir Path dynamic) throws Exception {
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(ViewsSourceRoots.none(), dynamic,
            new gg.jte.resolve.ResourceCodeResolver("none"));
        SourceTemplates templates = new SourceTemplates(
            gg.jte.TemplateEngine.create(resolver, classes, gg.jte.ContentType.Html), resolver);
        assertFalse(templates.hasTemplate("missing.jte"));
        // a file that appears for the name is not polled on every render, as the miss would be, but found by the
        // next lookup, which looks again
        Files.writeString(dynamic.resolve("missing.jte"), "<p>found</p>");
        assertFalse(resolver.fileTimesChanged());
        assertTrue(templates.hasTemplate("missing.jte"));
    }

    @Test
    void aFileOfTheDynamicSourceDirectoryThatAppearsWithTheTimeOfTheEpochIsFollowed(@TempDir Path dynamic) throws Exception {
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(ViewsSourceRoots.none(), dynamic,
            new gg.jte.resolve.ResourceCodeResolver("none"));
        long fromClassPath = resolver.getLastModified("page.jte");
        Path page = dynamic.resolve("page.jte");
        Files.writeString(page, "dynamic");
        Files.setLastModifiedTime(page, FileTime.fromMillis(0L));
        // a file with the time 0 is still a file the class path template had not: the next poll takes it up
        assertTrue(resolver.fileTimesChanged());
        resolver.refreshFileTimes();
        assertNotEquals(fromClassPath, resolver.getLastModified("page.jte"));
        assertEquals("dynamic", resolver.resolve("page.jte"));
        assertFalse(resolver.fileTimesChanged());
    }

    @Test
    void aFileOfTheDynamicSourceDirectoryThatAppearsDuringTheFirstLookupIsFollowed(@TempDir Path dynamic) throws Exception {
        Path page = dynamic.resolve("page.jte");
        // the file appears while the lookup is under way, once the dynamic source directory has been looked at
        ViewsSourceRoots appearing = new ViewsSourceRoots() {
            @Override
            public boolean isEnabled() {
                return true;
            }

            @Override
            public List<Path> roots() {
                return List.of();
            }

            @Override
            public java.util.Optional<Path> resolve(String viewName, String extension) {
                try {
                    if (!Files.exists(page)) {
                        Files.writeString(page, "dynamic");
                        Files.setLastModifiedTime(page, FileTime.fromMillis(1_000L));
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                return java.util.Optional.empty();
            }
        };
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(appearing, dynamic,
            new gg.jte.resolve.ResourceCodeResolver("none"));
        long fromClassPath = resolver.getLastModified("page.jte");
        // the class path, as the lookup found, with no time of a file: the next poll sees the file and takes it up
        assertTrue(resolver.fileTimesChanged());
        resolver.refreshFileTimes();
        assertNotEquals(fromClassPath, resolver.getLastModified("page.jte"));
        assertEquals("dynamic", resolver.resolve("page.jte"));
    }

    @Test
    void aLayoutOfTheDynamicSourceDirectoryIsCompiledAgainOnceItsFileChanges(@TempDir Path dynamic) throws Exception {
        Path layout = dynamic.resolve("dynamic/layout.jte");
        Files.createDirectories(layout.getParent());
        Files.writeString(layout, "@param gg.jte.Content content\n<header>one</header>${content}");
        Files.writeString(dynamic.resolve("dynamic/page.jte"), "@template.dynamic.layout(content = @`<p>page</p>`)");
        try (ApplicationContext context = run(Map.of("micronaut.views.jte.dynamic-source-path", dynamic.toString()))) {
            HtmlJteViewsRenderer<Map<String, Object>> renderer = renderer(context);
            assertTrue(render(renderer, "dynamic/page").contains("<header>one</header>"));

            // no change reports it: the time of the file does
            Files.writeString(layout, "@param gg.jte.Content content\n<header>two</header>${content}");
            Files.setLastModifiedTime(layout, FileTime.from(Instant.now().plusSeconds(10)));
            String body = render(renderer, "dynamic/page");
            assertTrue(body.contains("<header>two</header>") && body.contains("<p>page</p>"), body);

            // and a template added there is found
            Files.writeString(dynamic.resolve("dynamic/added.jte"), "<p>added</p>");
            assertTrue(render(renderer, "dynamic/added").contains("<p>added</p>"));
        }
    }

    @Test
    void aFileAddedToTheDynamicSourceDirectoryOverAClassPathTemplateIsAChangeOfFileTimes(@TempDir Path dynamic) throws Exception {
        SourceRootsCodeResolver resolver = new SourceRootsCodeResolver(ViewsSourceRoots.none(), dynamic,
            new gg.jte.resolve.ResourceCodeResolver("views"));
        // a dependency read from the class path, which the dynamic source directory does not hold yet
        resolver.getLastModified("tim.jte");
        assertFalse(resolver.fileTimesChanged());

        Files.writeString(dynamic.resolve("tim.jte"), "<p>dynamic</p>");
        // its appearance is seen before a render, so that it is compiled under the write lock
        assertTrue(resolver.fileTimesChanged());
        resolver.refreshFileTimes();
        assertFalse(resolver.fileTimesChanged());
    }

    private static String render(HtmlJteViewsRenderer<Map<String, Object>> renderer, String view) throws IOException {
        return render(renderer, view, Map.of());
    }

    private static String render(HtmlJteViewsRenderer<Map<String, Object>> renderer, String view, String name) {
        return render(renderer, view, Map.of("name", name));
    }

    private static String render(HtmlJteViewsRenderer<Map<String, Object>> renderer, String view, Map<String, Object> model) {
        StringWriter out = new StringWriter();
        try {
            renderer.render(view, model, null).writeTo(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toString();
    }

    private ApplicationContext run() {
        return run(Map.of());
    }

    private ApplicationContext run(Map<String, Object> properties) {
        Map<String, Object> all = new HashMap<>(properties);
        all.put(DevelopmentMode.PROPERTY, true);
        all.put("micronaut.views.jte.dynamic-path", classes.toString());
        ApplicationContext context = ApplicationContext.run(all);
        ((DefaultBeanContext) context).notifyResourceChange(
            new ResourceChange(ResourceKind.VIEWS, List.of(root), files, List.of(), true));
        return context;
    }

    @SuppressWarnings("unchecked")
    private static HtmlJteViewsRenderer<Map<String, Object>> renderer(ApplicationContext context) {
        return context.getBean(HtmlJteViewsRenderer.class);
    }

    private void renderAll(HtmlJteViewsRenderer<Map<String, Object>> renderer, String round, String marker, List<String> failures) throws Exception {
        CyclicBarrier start = new CyclicBarrier(PAGES);
        List<Future<String>> renders = new ArrayList<>();
        for (int i = 0; i < PAGES; i++) {
            String view = "race/page" + i;
            renders.add(executor.submit(() -> {
                start.await();
                StringWriter out = new StringWriter();
                renderer.render(view, Map.of("name", "Sergio"), null).writeTo(out);
                return out.toString();
            }));
        }
        for (int i = 0; i < PAGES; i++) {
            try {
                String body = renders.get(i).get(2, TimeUnit.MINUTES);
                assertTrue(body.contains("<title>page" + i + " " + marker + "</title>") && body.contains("<p>" + i + " Sergio</p>")
                    && body.contains("<header>page" + i + "</header>") && body.contains("<footer>footer</footer>"), body);
            } catch (ExecutionException e) {
                failures.add(round + ", page" + i + ": " + rootCause(e));
            }
        }
    }

    private static String layout(String marker) {
        return """
            @param gg.jte.Content content
            @param String title
            <html><head><title>${title} %s</title></head><body>@template.race.header(title = title)${content}@template.race.footer()</body></html>""".formatted(marker);
    }

    private static String rootCause(Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getClass().getName() + ": " + cause.getMessage();
    }

    private Path write(String name, String content) throws IOException {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }
}
