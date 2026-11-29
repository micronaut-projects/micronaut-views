package io.micronaut.views.http

import io.micronaut.context.ApplicationContext
import io.micronaut.context.annotation.Requires
import io.micronaut.core.annotation.Order
import io.micronaut.core.io.buffer.ReferenceCounted
import io.micronaut.core.order.Ordered
import io.micronaut.core.io.Writable
import io.micronaut.http.HttpAttributes
import io.micronaut.web.router.RouteAttributes
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.MutableHttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.ResponseFilter
import io.micronaut.http.annotation.ServerFilter
import io.micronaut.http.client.BlockingHttpClient
import io.micronaut.http.client.HttpClient
import io.micronaut.runtime.server.EmbeddedServer
import io.micronaut.views.ModelAndView
import io.micronaut.views.View
import io.micronaut.views.ViewsRenderer
import jakarta.inject.Singleton
import spock.lang.Requires as OnlyIf
import spock.lang.Specification

import java.util.concurrent.CopyOnWriteArrayList

class HeadRequestSpec extends Specification {

    void "a HEAD request for a view is answered as the GET is, with the model the route returned"() {
        given:
        EmbeddedServer server = ApplicationContext.run(EmbeddedServer, ['spec.name': 'HeadRequestSpec', 'micronaut.security.enabled': false])
        BlockingHttpClient client = server.applicationContext.createBean(HttpClient, server.URL).toBlocking()
        ResolvedModels resolved = server.applicationContext.getBean(ResolvedModels)

        when:
        HttpResponse<String> got = client.exchange(HttpRequest.GET('/greeting'), String)

        then:
        got.status() == HttpStatus.OK
        got.body() == 'Hello Ada'

        when: "the server has taken the body off the response of a HEAD request by the time a view is resolved"
        HttpResponse<String> head = client.exchange(HttpRequest.HEAD('/greeting'), String)

        then: "the view is resolved with the model of the route, whether the server goes on to render it or not"
        head.status() == HttpStatus.OK
        head.contentType.map { it.name }.orElse(null) == got.contentType.map { it.name }.orElse(null)
        !head.body.present
        resolved.ofHeadRequests == [[name: 'Ada']]

        when: "the route answers later"
        HttpResponse<String> later = client.exchange(HttpRequest.HEAD('/greeting/later'), String)

        then:
        later.status() == HttpStatus.OK
        resolved.ofHeadRequests == [[name: 'Ada'], [name: 'Ada']]

        cleanup:
        client.close()
        server.close()
    }

    void "the view of a HEAD response is resolved with what the route returned, which the server keeps in an attribute"() {
        given:
        ApplicationContext context = ApplicationContext.run(['spec.name': 'HeadRequestSpec', 'micronaut.security.enabled': false])
        ModelAndViewResponseBodySwapper swapper = context.getBean(ModelAndViewResponseBodySwapper)
        def route = context.getBeanDefinition(GreetingController).findMethod('greeting').get()

        when: "the response of a HEAD request, as a filter finds it: no body, and what the route returned beside it"
        MutableHttpResponse<Object> response = HttpResponse.ok()
        response.setAttribute(HttpAttributes.ROUTE_MATCH, route)
        RouteAttributes.setHeadBody(response, [name: 'Ada'])
        ModelAndView<?> head = swapper.swap(HttpRequest.HEAD('/greeting'), response).get().body()

        then:
        head.view.get() == 'greeting'
        head.model.get() == [name: 'Ada']

        when: "the same response of a GET request has no model to give"
        ModelAndView<?> get = swapper.swap(HttpRequest.GET('/greeting'), response).get().body()

        then:
        !get.model.present

        when: "the route returned a body that counts its references, which the server released before it kept it"
        boolean read = false
        ReferenceCounted released = new ReferenceCounted() {
            @Override
            ReferenceCounted retain() {
                read = true
                return this
            }

            @Override
            boolean release() {
                read = true
                return true
            }
        }
        MutableHttpResponse<Object> ofBuffer = HttpResponse.ok()
        ofBuffer.setAttribute(HttpAttributes.ROUTE_MATCH, route)
        RouteAttributes.setHeadBody(ofBuffer, released)
        ModelAndView<?> headOfBuffer = swapper.swap(HttpRequest.HEAD('/greeting'), ofBuffer).get().body()

        then: "it is not the model of the view"
        headOfBuffer.view.get() == 'greeting'
        !headOfBuffer.model.present
        !read

        cleanup:
        context.close()
    }

    void "a type is found by the name of what it is, extends or implements"() {
        expect:
        ModelAndViewResponseBodySwapper.isOfType(type, name) == found

        where:
        type          | name                      || found
        ArrayList     | 'java.util.ArrayList'     || true
        ArrayList     | 'java.util.AbstractList'  || true
        ArrayList     | 'java.util.List'          || true
        ArrayList     | 'java.lang.Iterable'      || true
        List          | 'java.util.Collection'    || true
        ArrayList     | 'java.lang.AutoCloseable' || false
        Object        | 'java.util.List'          || false
        null          | 'java.util.List'          || false
    }

    @OnlyIf({ HeadRequestSpec.bodyElements() != null })
    void "a body of elements, which the server closes for a HEAD request, is not the model of the view"() {
        given:
        ApplicationContext context = ApplicationContext.run(['spec.name': 'HeadRequestSpec', 'micronaut.security.enabled': false])
        ModelAndViewResponseBodySwapper swapper = context.getBean(ModelAndViewResponseBodySwapper)
        def route = context.getBeanDefinition(GreetingController).findMethod('greeting').get()

        when: "what the route returned is a body of elements"
        boolean read = false
        Object elements = { -> read = true; null }.asType(bodyElements())
        MutableHttpResponse<Object> response = HttpResponse.ok()
        response.setAttribute(HttpAttributes.ROUTE_MATCH, route)
        RouteAttributes.setHeadBody(response, elements)
        ModelAndView<?> head = swapper.swap(HttpRequest.HEAD('/greeting'), response).get().body()

        then:
        head.view.get() == 'greeting'
        !head.model.present
        !read

        cleanup:
        context.close()
    }

    /**
     * The type of a body of elements, where the release of Micronaut the spec runs on has it: it is of 5.3.
     */
    static Class<?> bodyElements() {
        try {
            return Class.forName('io.micronaut.http.body.BodyElements')
        } catch (ClassNotFoundException ignored) {
            return null
        }
    }

    @Requires(property = 'spec.name', value = 'HeadRequestSpec')
    @Controller
    static class GreetingController {
        @Get('/greeting')
        @View('greeting')
        Map<String, Object> greeting() {
            [name: 'Ada']
        }

        @Get('/greeting/later')
        @View('greeting')
        java.util.concurrent.CompletableFuture<Map<String, Object>> later() {
            java.util.concurrent.CompletableFuture.supplyAsync { [name: 'Ada'] as Map<String, Object> }
        }
    }

    /**
     * The models of the views that were resolved for HEAD requests, read from the response after the filter that
     * resolves them, and so before anything is rendered.
     */
    @Requires(property = 'spec.name', value = 'HeadRequestSpec')
    @ServerFilter(ServerFilter.MATCH_ALL_PATTERN)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    static class ResolvedModels {
        final List<Object> ofHeadRequests = new CopyOnWriteArrayList<>()

        @ResponseFilter
        void resolved(HttpRequest<?> request, MutableHttpResponse<?> response) {
            if (request.method == io.micronaut.http.HttpMethod.HEAD) {
                Object body = response.body()
                ofHeadRequests.add(body instanceof ModelAndView ? body.model.orElse(null) : body)
            }
        }
    }

    /**
     * A renderer whose view needs its model, as a template that reads a property of it does.
     */
    @Requires(property = 'spec.name', value = 'HeadRequestSpec')
    @Singleton
    static class GreetingRenderer implements ViewsRenderer<Map<String, Object>, HttpRequest<?>> {
        final List<Map<String, Object>> models = new CopyOnWriteArrayList<>()

        @Override
        Writable render(String viewName, Map<String, Object> data, HttpRequest<?> request) {
            models.add(data)
            return { Writer writer -> writer.write('Hello ' + data.name) } as Writable
        }

        @Override
        boolean exists(String viewName) {
            viewName == 'greeting'
        }
    }
}
