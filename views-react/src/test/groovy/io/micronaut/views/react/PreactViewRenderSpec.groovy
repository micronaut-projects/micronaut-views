package io.micronaut.views.react

import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.Property
import io.micronaut.http.HttpRequest
import io.micronaut.json.JsonMapper
import io.micronaut.core.io.Writable
import io.micronaut.test.extensions.spock.annotation.MicronautTest
import jakarta.inject.Inject
import spock.lang.Specification

import java.time.Instant
/**
 * Preact is an alternative implementation of React that focuses on being smaller and having fewer sharp edges in
 * the API at a cost in features. We verify here that we can handle Preact apps without the compatability API they
 * provide.
 */
@MicronautTest(startApplication = false)
@Property(name = "micronaut.views.react.client-bundle-url", value = "/static/client.preact.js")
@Property(name = "micronaut.views.react.server-bundle-path", value = "classpath:views/ssr-components.preact.mjs")
@Property(name = "micronaut.views.react.render-script", value = "classpath:io/micronaut/views/react/preact.js")
class PreactViewRenderSpec extends Specification {
    @Inject
    ReactViewsRenderer<?> renderer

    void "views can be rendered with basic props and no request"() {
        when:
        Writable writable = renderer.render("App", TestProps.basic, null)
        String result = WritableUtils.writableToString(writable).orElseThrow()

        then:
        result.contains("/static/client.preact.js")
        result.contains("Hello there")  // static HTML
        result.contains("\"name\":\"Mike\"")  // props
    }

    void "views can be rendered with basic props with a request"() {
        given:
        HttpRequest<?> req = Mock()
        req.getUri() >> URI.create("https://localhost/demopage")

        when:
        Writable writable = renderer.render("App", TestProps.basic, req)
        String result = WritableUtils.writableToString(writable).orElseThrow()

        then:
        result.contains("/static/client.preact.js")
        result.contains("\"name\":\"Mike\"")  // props
        result.contains("URL is https://localhost/demopage")
    }

    static final String MARKUP = 'A</script><script>alert(1)</script><!-- & \u2028 "quoted" \\ end'

    /**
     * What a browser takes for the script that defines the props: all that is between the start of that script
     * and the first end tag after it, which is where HTML ends a script whatever the script says.
     */
    private static String bootstrapScript(String page) {
        String start = '<script type="text/javascript">var Micronaut = '
        int from = page.indexOf(start)
        assert from >= 0
        from += start.length()
        int to = page.indexOf('</script>', from)
        assert page.substring(to - 1, to) == ';'
        page.substring(from, to - 1)
    }

    void "text of the props that reads as markup does not end the script that hands the props to the browser"() {
        when:
        String result = WritableUtils.writableToString(renderer.render("App", TestProps.basic + [name: MARKUP], null)).orElseThrow()
        String script = bootstrapScript(result)

        then: "the script is one JSON document, with none of the characters HTML reads in a script"
        !script.contains('<')
        !script.contains('>')
        !script.contains('&')
        !script.contains('\u2028')

        and: "the browser reads the text back as it was"
        new groovy.json.JsonSlurper().parseText(script).rootProps.name == MARKUP

        and: "and no script of the text is in the page"
        !result.contains('<script>alert(1)</script>')
    }

    void "the same holds where the props are given as JSON"() {
        given:
        ApplicationContext context = ApplicationContext.run(
            'micronaut.views.react.props-as-json': true,
            'micronaut.views.react.client-bundle-url': '/static/client.preact.js',
            'micronaut.views.react.server-bundle-path': 'classpath:views/ssr-components.preact.mjs',
            'micronaut.views.react.render-script': 'classpath:io/micronaut/views/react/preact.js')
        CardProps props = new CardProps(MARKUP, CardProps.Genre.NOVEL, Instant.parse("2026-11-27T10:15:30Z"), 880, "not for the page", [MARKUP, "long"])

        when:
        String result = WritableUtils.writableToString(context.getBean(ReactViewsRenderer).render("Card", props, null)).orElseThrow()
        String script = bootstrapScript(result)
        Map<String, Object> rootProps = context.getBean(JsonMapper).readValue(script, Map).rootProps as Map<String, Object>

        then:
        !script.contains('<')
        !script.contains('>')
        !script.contains('&')
        rootProps.title == MARKUP
        rootProps.tags == [MARKUP, "long"]
        rootProps.genre == 'NOVEL'
        !result.contains('<script>alert(1)</script>')

        cleanup:
        context.close()
    }
}
