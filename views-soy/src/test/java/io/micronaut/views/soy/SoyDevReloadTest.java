package io.micronaut.views.soy;

import com.google.template.soy.SoyFileSet;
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
import io.micronaut.core.io.Writable;
import io.micronaut.views.ReloadableViewsRenderer;
import io.micronaut.views.ViewsRenderer;
import io.micronaut.views.View;
import io.micronaut.views.ViewsSourceRoots;
import jakarta.inject.Singleton;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoyDevReloadTest {

    private static final String SPEC = "SoyDevReloadTest";
    private static final String PAGE = """
        {namespace devreload}
        {template page}
          {@param name: string}
          <p>%s {$name}</p>
        {/template}
        """;

    @TempDir
    Path root;

    @Test
    void inDevelopmentModeAnEditedFileSetIsCompiledAgainAfterTheChange() throws IOException {
        Path page = write("devreload.soy", PAGE.formatted("one"));
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, devProperties());
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            assertInstanceOf(ReloadableViewsRenderer.class, context.getBean(SoySauceViewsRenderer.class));
            assertTrue(get(client, "/devreload/page").contains("one Sergio"));

            // compiled once, until the change arrives
            Files.writeString(page, PAGE.formatted("two"));
            assertTrue(get(client, "/devreload/page").contains("one Sergio"));
            notify(context, List.of(page), false);
            assertTrue(get(client, "/devreload/page").contains("two Sergio"));
        }
    }

    @Test
    void inDevelopmentModeAFileSetThatDoesNotCompileFailsToRenderUntilItCompilesAgain() throws IOException {
        Path page = write("devreload.soy", PAGE.formatted("one"));
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, devProperties());
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            assertTrue(get(client, "/devreload/page").contains("one Sergio"));

            Files.writeString(page, "{namespace devreload}\n{template page}\n  {if}\n{/template}\n");
            notify(context, List.of(page), false);
            assertThrows(HttpClientResponseException.class, () -> get(client, "/devreload/page"));
            // a view of a Soy namespace the last compilation does not have exists while the file set does not
            // compile, so that rendering it reports the compilation error rather than that it is missing
            SoySauceViewsRenderer<?> soy = context.getBean(SoySauceViewsRenderer.class);
            assertTrue(soy.exists("devreload.added"));
            // a view of another renderer is still that renderer's, which the locator asks after Soy
            assertFalse(soy.exists("other"));
            assertFalse(soy.exists("unrelated.page"));
            assertEquals("<p>from the other renderer</p>", get(client, "/devreload/other"));

            Files.writeString(page, PAGE.formatted("three"));
            notify(context, List.of(page), false);
            assertTrue(get(client, "/devreload/page").contains("three Sergio"));

            // a file the provider adds is removed: the provider fails, and so does rendering, until it is back
            Files.delete(page);
            ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.VIEWS, List.of(root), List.of(), List.of(page), false));
            assertThrows(HttpClientResponseException.class, () -> get(client, "/devreload/page"));
            Files.writeString(page, PAGE.formatted("four"));
            notify(context, List.of(page), false);
            assertTrue(get(client, "/devreload/page").contains("four Sergio"));
        }
    }

    @Test
    void inDevelopmentModeAFileSetThatStopsCompilingBeforeAnyLookupStillOwnsItsNamespaces() throws IOException {
        Path page = write("devreload.soy", PAGE.formatted("one"));
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, devProperties());
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            // created, so that it watches, with no view looked up yet
            SoySauceViewsRenderer<?> soy = context.getBean(SoySauceViewsRenderer.class);

            // a Soy file of the source root the provider does not add is not part of the file set
            write("unused.soy", "{namespace unused}\n{template page}\n  <p>unused</p>\n{/template}\n");
            // a template is added with an error before any view was looked up
            Files.writeString(page, PAGE.formatted("one") + "{template added}\n  {$undeclared}\n{/template}\n");
            notify(context, List.of(page), false);
            // the namespace of the file set that failed is Soy's, so that the error is reported for the new template
            assertTrue(soy.exists("devreload.added"));
            assertFalse(soy.exists("unrelated.page"));
            assertFalse(soy.exists("unused.page"));
            assertFalse(soy.exists("other"));
            assertThrows(HttpClientResponseException.class, () -> get(client, "/devreload/page"));
            assertEquals("<p>from the other renderer</p>", get(client, "/devreload/other"));
        }
    }

    @Test
    void inDevelopmentModeANamespaceRenamedByACompilationIsNoLongerSoysOnceTheNextFails() throws IOException {
        Path page = write("devreload.soy", PAGE.formatted("one"));
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, devProperties())) {
            ApplicationContext context = server.getApplicationContext();
            SoySauceViewsRenderer<?> soy = context.getBean(SoySauceViewsRenderer.class);
            assertTrue(soy.exists("devreload.page"));

            // the namespace is renamed, and compiles: devreload.page is no longer Soy's
            Files.writeString(page, PAGE.formatted("one").replace("{namespace devreload}", "{namespace renamed}"));
            notify(context, List.of(page), false);
            assertFalse(soy.exists("devreload.page"));
            assertTrue(soy.exists("renamed.page"));

            // the next compilation fails: the lookup of the renamed namespace's page is kept, not the one before it
            Files.writeString(page, "{namespace renamed}\n{template page}\n  {if}\n{/template}\n");
            notify(context, List.of(page), false);
            assertFalse(soy.exists("devreload.page"));
            assertTrue(soy.exists("renamed.added"));
        }
    }

    @Test
    void inDevelopmentModeANamespaceInACommentIsNotTheOneAFailedFileSetDeclares() throws IOException {
        Path page = write("devreload.soy", PAGE.formatted("one"));
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, devProperties())) {
            ApplicationContext context = server.getApplicationContext();
            SoySauceViewsRenderer<?> soy = context.getBean(SoySauceViewsRenderer.class);

            // a leading comment shows a namespace command, before the file's own, and the file stops compiling
            // a line comment holding a slash-star, and a documentation comment below the namespace command
            Files.writeString(page, "/**\n * Usage: {namespace example}\n */\n// {namespace commented}\n// Generated from templates/*.soy\n"
                + PAGE.formatted("one").replace("{template page}", "/** The page. */\n{template page}")
                + "{template added}\n  {$undeclared}\n{/template}\n");
            notify(context, List.of(page), false);
            assertTrue(soy.exists("devreload.added"));
            assertFalse(soy.exists("example.page"));
            assertFalse(soy.exists("commented.page"));
        }
    }

    @Test
    void theNamespaceOfASoyFileIsItsCommandOutsideComments() {
        assertEquals(Optional.of("sample.pages"), DevelopmentSoySauceViewsRenderer.declaredNamespace("{namespace sample.pages}\n"));
        assertEquals(Optional.of("real"), DevelopmentSoySauceViewsRenderer.declaredNamespace(
            "/** {namespace example} */\n/*\n{namespace block}\n*/\n  // {namespace line}\n{namespace real requirecss=\"a\"}\n"));
        assertEquals(Optional.of("real"), DevelopmentSoySauceViewsRenderer.declaredNamespace("{namespace real} // {namespace after}\n"));
        assertEquals(Optional.empty(), DevelopmentSoySauceViewsRenderer.declaredNamespace("// {namespace only}\n"));
        // a slash-star inside a line comment opens no block comment
        assertEquals(Optional.of("pages"), DevelopmentSoySauceViewsRenderer.declaredNamespace(
            "// Generated from templates/*.soy\n{namespace pages}\n\n/** A page. */\n{template page}\n{/template}\n"));
        // a double slash with no white space before it, as in a URL, opens no line comment, so the slash-star after
        // it opens a block comment that hides the namespace command below
        assertEquals(Optional.of("pages"), DevelopmentSoySauceViewsRenderer.declaredNamespace(
            "see https://example.com/*\n{namespace commented}\n*/\n{namespace pages}\n"));
    }

    @Test
    void outsideDevelopmentModeTheFileSetComesFromTheClassPathAndIsNotCompiledAgain() throws IOException {
        Path home = write("home.soy", "{namespace sample}\n{template home}\n  <p>from the source root</p>\n{/template}\n");
        try (EmbeddedServer server = ApplicationContext.run(EmbeddedServer.class, Map.of("spec.name", SPEC,
                "micronaut.views.source-roots", List.of(root.toString())));
             HttpClient client = HttpClient.create(server.getURL())) {
            ApplicationContext context = server.getApplicationContext();
            assertFalse(context.getBean(ViewsSourceRoots.class).isEnabled());
            // the production renderer, which compiles the file set once and has no development behaviour
            assertEquals(SoySauceViewsRenderer.class, context.getBean(SoySauceViewsRenderer.class).getClass());
            assertFalse(context.containsBean(DevelopmentSoySauceViewsRenderer.class));
            assertTrue(context.getBean(SoyTemplateSources.class).resolve("home.soy").orElseThrow().getPath().endsWith("/views/home.soy"));
            assertFalse(context.getBean(SoyTemplateSources.class).resolve("home.soy").orElseThrow().getPath().startsWith(root.toRealPath().toString()));

            String before = get(client, "/devreload/home");
            assertTrue(before.contains("username: <span>sdelamo</span>"), before);
            notify(context, List.of(home), true);
            notify(context, List.of(home), false);
            assertEquals(before, get(client, "/devreload/home"));
        }
    }

    private Map<String, Object> devProperties() {
        return Map.of(DevelopmentMode.PROPERTY, true, "spec.name", SPEC,
            "micronaut.views.source-roots", List.of(root.toString()));
    }

    private Path write(String name, String content) throws IOException {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    private void notify(ApplicationContext context, List<Path> changed, boolean initial) {
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.VIEWS, List.of(root), changed, List.of(), initial));
    }

    private static String get(HttpClient client, String path) {
        return client.toBlocking().retrieve(path);
    }

    @Requires(property = "spec.name", value = SPEC)
    @Singleton
    static class DevReloadFileSetProvider implements SoyFileSetProvider {

        private final SoyTemplateSources sources;
        private final ApplicationContext context;

        DevReloadFileSetProvider(SoyTemplateSources sources, ApplicationContext context) {
            this.sources = sources;
            this.context = context;
        }

        @Override
        public SoyFileSet provideSoyFileSet() {
            SoyFileSet.Builder builder = SoyFileSet.builder();
            if (context.getBean(ViewsSourceRoots.class).isEnabled()) {
                return sources.add(builder, "devreload.soy").build();
            }
            return sources.add(builder, "home.soy").build();
        }
    }

    @Requires(property = "spec.name", value = SPEC)
    @Controller("/devreload")
    static class DevReloadController {

        @View("devreload.page")
        @Get("/page")
        Map<String, Object> page() {
            return Map.of("name", "Sergio");
        }

        @View("sample.home")
        @Get("/home")
        Map<String, Object> home() {
            return Map.of("loggedIn", true, "username", "sdelamo");
        }

        @View("other")
        @Get("/other")
        Map<String, Object> other() {
            return Map.of();
        }
    }

    /**
     * Another engine's renderer, with the view {@code other}. Having more type arguments than the Soy renderer, it
     * is asked after it.
     *
     * @param <T> The model type
     * @param <R> The request type
     */
    @Requires(property = "spec.name", value = SPEC)
    @Singleton
    static class OtherRenderer<T, R> implements ViewsRenderer<T, R> {

        @Override
        public Writable render(String viewName, T data, R request) {
            return writer -> writer.write("<p>from the other renderer</p>");
        }

        @Override
        public boolean exists(String viewName) {
            return "other".equals(viewName);
        }
    }
}
