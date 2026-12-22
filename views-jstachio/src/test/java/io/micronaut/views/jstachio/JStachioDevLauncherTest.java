package io.micronaut.views.jstachio;

import io.micronaut.context.ApplicationContext;
import io.micronaut.dev.tck.ReloadHarness;
import io.micronaut.runtime.server.EmbeddedServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A tiny JStachio application started by the development launcher, {@code MicronautDevMain}. Its template is
 * compiled into a class by the annotation processor, so an edit of it is a class change: the next generation
 * renders it, with nothing to watch in views.
 */
class JStachioDevLauncherTest {

    private static final String PAGE = """
        package example;

        import io.jstach.jstache.JStache;

        @JStache(template = "<p>%s {{name}}</p>")
        public record Page(String name) {
        }
        """;

    private static final String CONTROLLER = """
        package example;

        import io.micronaut.http.MediaType;
        import io.micronaut.http.annotation.Controller;
        import io.micronaut.http.annotation.Get;
        import io.micronaut.http.annotation.Produces;

        @Controller("/launcher")
        public class PageController {
            @Produces(MediaType.TEXT_HTML)
            @Get
            Page page() {
                return new Page("Sergio");
            }
        }
        """;

    @TempDir
    Path project;

    @Test
    void anEditedTemplateIsRenderedByTheNextGeneration() throws Exception {
        try (ReloadHarness harness = ReloadHarness.inDirectory(project)) {
            harness.property("micronaut.server.port", "-1")
                .source("example.Page", PAGE.formatted("one"))
                .source("example.PageController", CONTROLLER);
            ApplicationContext started = harness.start();
            URI uri = awaitServer(started.getBean(EmbeddedServer.class)).getURI().resolve("/launcher");
            assertTrue(get(uri).contains("one Sergio"));

            harness.source("example.Page", PAGE.formatted("two"));
            ApplicationContext next = harness.reload();
            assertEquals(2, harness.generation());
            uri = awaitServer(next.getBean(EmbeddedServer.class)).getURI().resolve("/launcher");
            assertTrue(get(uri).contains("two Sergio"));
        }
    }

    @Test
    void anEditedTemplateFileIsRenderedOnceItsRecordIsCompiledAgain() throws Exception {
        try (ReloadHarness harness = ReloadHarness.inDirectory(project)) {
            harness.property("micronaut.server.port", "-1")
                // as a build configures JStachio: where the templates of the resources are
                .manifest("micronaut.dev.compile.java.options", "-Ajstache.resourcesPath=" + project.resolve("src/main/resources"))
                .resource("example/page.mustache", "<p>one {{name}}</p>")
                .source("example.Page", """
                    package example;

                    import io.jstach.jstache.JStache;

                    @JStache(path = "example/page.mustache")
                    public record Page(String name) {
                    }
                    """)
                .source("example.PageController", CONTROLLER);
            ApplicationContext started = harness.start();
            URI uri = awaitServer(started.getBean(EmbeddedServer.class)).getURI().resolve("/launcher");
            assertTrue(get(uri).contains("one Sergio"));

            // only the template file is edited: a resource change, which compiles nothing, so the renderer the
            // annotation processor generated from the template is the one compiled before
            harness.resource("example/page.mustache", "<p>two {{name}}</p>");
            ApplicationContext same = harness.reload();
            uri = awaitServer(same.getBean(EmbeddedServer.class)).getURI().resolve("/launcher");
            String unchanged = get(uri);
            assertTrue(unchanged.contains("one Sergio"), unchanged);

            // the manual trigger compiles every source, the record whose template it is included: its renderer is
            // generated again from the edited file, and the next generation renders it
            int generation = harness.runtime().generation();
            harness.runtime().reload();
            ApplicationContext next = harness.runtime().awaitGeneration(generation + 1, Duration.ofSeconds(60));
            uri = awaitServer(next.getBean(EmbeddedServer.class)).getURI().resolve("/launcher");
            String body = get(uri);
            assertTrue(body.contains("two Sergio"), body);
        }
    }

    private static EmbeddedServer awaitServer(EmbeddedServer server) throws InterruptedException {
        // the launcher hands over the context once it started; the application starts its server right after
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (!server.isRunning() && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(server.isRunning(), "The server did not start");
        return server;
    }

    private static String get(URI uri) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> response = client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, response.statusCode(), response.body());
            return response.body();
        }
    }
}
