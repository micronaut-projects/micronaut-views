package io.micronaut.views.docs.velocity

//tag::clazz[]
import io.micronaut.context.event.BeanCreatedEvent
import io.micronaut.context.event.BeanCreatedEventListener
import jakarta.inject.Singleton
import org.apache.velocity.app.VelocityEngine
import org.apache.velocity.app.event.implement.EscapeHtmlReference
import org.apache.velocity.runtime.RuntimeConstants

@Singleton
class HtmlEscapingListener : BeanCreatedEventListener<VelocityEngine> {

    override fun onCreated(event: BeanCreatedEvent<VelocityEngine>): VelocityEngine {
        val engine = event.bean
        engine.setProperty(RuntimeConstants.EVENTHANDLER_REFERENCEINSERTION, EscapeHtmlReference::class.java.name)
        return engine
    }
}
//end::clazz[]
