package example.micronaut;

import example.micronaut.test.TemplateTest;
import io.micronaut.http.client.HttpClient;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

@MicronautTest
public class VelocityTest extends TemplateTest {

    @Test
    void testHtmlEscaping(@Client("/") HttpClient httpClient) {
        String body = httpClient.toBlocking().retrieve("/escaped");
        assertTrue(body.contains("username: <span>&lt;b&gt;test-user&lt;/b&gt;</span>"), body);
    }
}
