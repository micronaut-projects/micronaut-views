package io.micronaut.views.thymeleaf;

import io.micronaut.context.ApplicationContext;
import io.micronaut.context.DefaultBeanContext;
import io.micronaut.context.annotation.Requires;
import io.micronaut.context.env.DevelopmentMode;
import io.micronaut.context.reload.ResourceKind;
import io.micronaut.context.watch.ResourceChange;
import io.micronaut.http.annotation.Controller;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.views.ReloadableViewsRenderer;
import io.micronaut.views.View;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.exceptions.TemplateInputException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThymeleafDevReloadTest {

    private static final String SPEC = "ThymeleafDevReloadTest";

    @TempDir
    Path root;

    @Test
    void inDevelopmentModeAnEditedTemplateIsRenderedOnTheNextRequestWithoutARestart() throws IOException {
        Path page = write("devreload/page.html", "<p th:text=\"'one ' + ${name}\"></p>");
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of(DevelopmentMode.PROPERTY, true, "spec.name", SPEC));
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            // the launcher reports the startup state of its views roots
            notify(context, List.of(page), List.of(), true);
            assertTrue(get(client, "/devreload/page").contains("one Sergio"));

            // the template is read from the source root, and the engine's cache holds it until the change arrives
            Files.writeString(page, "<p th:text=\"'two ' + ${name}\"></p>");
            assertTrue(get(client, "/devreload/page").contains("one Sergio"));
            notify(context, List.of(page), List.of(), false);
            assertTrue(get(client, "/devreload/page").contains("two Sergio"));
        }
    }

    @Test
    void inDevelopmentModeAnEditedLayoutOfAnotherExtensionIsSeenByThePagesThatUseIt() throws IOException {
        Path layout = write("devreload/layout.xml", "<div th:fragment=\"banner\">first banner</div>");
        Path page = write("devreload/layout-page.html", "<main><div th:replace=\"~{devreload/layout.xml :: banner}\"></div></main>");
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of(DevelopmentMode.PROPERTY, true, "spec.name", SPEC));
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            notify(context, List.of(layout, page), List.of(), true);
            assertTrue(get(client, "/devreload/layout-page").contains("first banner"));
            // a view named with an extension of its own is found where the resolver reads it
            assertTrue(context.getBean(ThymeleafViewsRenderer.class).exists("devreload/layout.xml"));

            Files.writeString(layout, "<div th:fragment=\"banner\">second banner</div>");
            notify(context, List.of(layout), List.of(), false);
            assertTrue(get(client, "/devreload/layout-page").contains("second banner"));
        }
    }

    @Test
    void inDevelopmentModeAViewExistsWhereTheResolverReadsIt() throws IOException {
        // .v2 is no extension Thymeleaf recognizes: it reads invoice.v2.html
        Path unread = write("devreload/invoice.v2", "<p>never read</p>");
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of(DevelopmentMode.PROPERTY, true, "spec.name", SPEC));
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            notify(context, List.of(unread), List.of(), true);
            ThymeleafViewsRenderer<?> renderer = context.getBean(ThymeleafViewsRenderer.class);
            assertFalse(renderer.exists("devreload/invoice.v2"));
            assertThrows(HttpClientResponseException.class, () -> get(client, "/devreload/invoice"));

            Path read = write("devreload/invoice.v2.html", "<p>invoice two</p>");
            notify(context, List.of(read), List.of(), false);
            assertTrue(renderer.exists("devreload/invoice.v2"));
            assertTrue(get(client, "/devreload/invoice").contains("invoice two"));
        }
    }

    @Test
    void inDevelopmentModeAViewOnlyOnTheClassPathExistsWhereTheResolverReadsIt() {
        // devreload/classpath-only.xml is a test resource, in no source root: the resolver reads it as it is named
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of(DevelopmentMode.PROPERTY, true, "spec.name", SPEC));
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            notify(context, List.of(), List.of(), true);
            ThymeleafViewsRenderer<?> renderer = context.getBean(ThymeleafViewsRenderer.class);
            assertTrue(renderer.exists("devreload/classpath-only.xml"));
            assertFalse(renderer.exists("devreload/classpath-only"));
            assertTrue(get(client, "/devreload/classpath-only").contains("<name>Sergio</name>"));
        }
    }

    @Test
    void inDevelopmentModeAViewAboveTheViewsFolderIsReadNeitherFromASourceRootNorFromTheClassPath() throws IOException {
        // outside-views.html is at the root of the test class path, above the views folder
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of(DevelopmentMode.PROPERTY, true, "spec.name", SPEC));
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            notify(context, List.of(), List.of(), true);
            assertFalse(context.getBean(ThymeleafViewsRenderer.class).exists("../outside-views"));
            HttpClientResponseException e = assertThrows(HttpClientResponseException.class, () -> get(client, "/devreload/outside"));
            assertFalse(e.getResponse().getBody(String.class).orElse("").contains("outside the views folder"));
            // nor does the resolver read it, asked directly
            TemplateEngine engine = context.getBean(TemplateEngine.class);
            assertThrows(TemplateInputException.class, () -> engine.process("../outside-views", new Context(Locale.ENGLISH)));
        }
    }

    @Test
    void inDevelopmentModeAForcedSuffixWithNoExtensionWatchesEveryViewsFile() throws IOException {
        Path page = write("devreload/page-view", "<p th:text=\"'one ' + ${name}\"></p>");
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of(DevelopmentMode.PROPERTY, true, "spec.name", SPEC,
                "micronaut.views.thymeleaf.force-suffix", true, "micronaut.views.thymeleaf.suffix", "-view"));
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            assertEquals(Set.of(), ((ReloadableViewsRenderer<?, ?>) context.getBean(ThymeleafViewsRenderer.class)).extensions());
            notify(context, List.of(page), List.of(), true);
            assertTrue(get(client, "/devreload/page").contains("one Sergio"));

            // cached until the change arrives, which the renderer's watch selects
            Files.writeString(page, "<p th:text=\"'two ' + ${name}\"></p>");
            assertTrue(get(client, "/devreload/page").contains("one Sergio"));
            notify(context, List.of(page), List.of(), false);
            assertTrue(get(client, "/devreload/page").contains("two Sergio"));
        }
    }

    @Test
    void outsideDevelopmentModeTemplatesAreReadFromTheClassPathAndNothingIsWatched() throws IOException {
        // a source root holding a different home page is configured, and ignored outside development mode
        Path home = write("home.html", "<p>from the source root</p>");
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of("spec.name", SPEC,
                "micronaut.views.source-roots", List.of(root.toString())));
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            ThymeleafViewsRenderer<?> renderer = context.getBean(ThymeleafViewsRenderer.class);
            assertFalse(renderer.templateResolver instanceof SourceRootsTemplateResolver);
            // the production renderer, with no development behaviour
            assertEquals(ThymeleafViewsRenderer.class, renderer.getClass());
            assertFalse(renderer.exists("devreload/page"));

            String before = get(client, "/devreload/home");
            assertTrue(before.contains("username: <span>sdelamo</span>"), before);
            notify(context, List.of(home), List.of(), true);
            notify(context, List.of(home), List.of(), false);
            assertEquals(before, get(client, "/devreload/home"));
        }
    }

    @Test
    void theRendererWatchesItsSuffixOnlyWhenTheResolverForcesIt() {
        try (ApplicationContext context = ApplicationContext.run(Map.of(DevelopmentMode.PROPERTY, true))) {
            assertEquals(Set.of(), ((ReloadableViewsRenderer<?, ?>) context.getBean(ThymeleafViewsRenderer.class)).extensions());
        }
        try (ApplicationContext context = ApplicationContext.run(Map.of(DevelopmentMode.PROPERTY, true, "micronaut.views.thymeleaf.force-suffix", true))) {
            assertEquals(Set.of("html"), ((ReloadableViewsRenderer<?, ?>) context.getBean(ThymeleafViewsRenderer.class)).extensions());
        }
    }

    private Path write(String name, String content) throws IOException {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    private void notify(ApplicationContext context, List<Path> changed, List<Path> removed, boolean initial) {
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.VIEWS, List.of(root), changed, removed, initial));
    }

    private static String get(HttpClient client, String path) {
        return client.toBlocking().retrieve(path);
    }

    @Requires(property = "spec.name", value = SPEC)
    @Controller("/devreload")
    static class DevReloadController {

        @View("devreload/page")
        @Get("/page")
        Map<String, Object> page() {
            return Map.of("name", "Sergio");
        }

        @View("devreload/layout-page")
        @Get("/layout-page")
        Map<String, Object> layoutPage() {
            return Map.of();
        }

        @View("home")
        @Get("/home")
        Map<String, Object> home() {
            return Map.of("loggedIn", true, "username", "sdelamo");
        }

        @View("devreload/invoice.v2")
        @Get("/invoice")
        Map<String, Object> invoice() {
            return Map.of();
        }

        @View("devreload/classpath-only.xml")
        @Get("/classpath-only")
        Map<String, Object> classpathOnly() {
            return Map.of("name", "Sergio");
        }

        @View("../outside-views")
        @Get("/outside")
        Map<String, Object> outside() {
            return Map.of();
        }
    }
}
