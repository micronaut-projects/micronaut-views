package io.micronaut.views.docs.velocity;

//tag::clazz[]
import io.micronaut.context.event.BeanCreatedEvent;
import io.micronaut.context.event.BeanCreatedEventListener;
import jakarta.inject.Singleton;
import org.apache.velocity.app.VelocityEngine;
import org.apache.velocity.app.event.implement.EscapeHtmlReference;
import org.apache.velocity.runtime.RuntimeConstants;

@Singleton
public class HtmlEscapingListener implements BeanCreatedEventListener<VelocityEngine> {

    @Override
    public VelocityEngine onCreated(BeanCreatedEvent<VelocityEngine> event) {
        VelocityEngine engine = event.getBean();
        engine.setProperty(RuntimeConstants.EVENTHANDLER_REFERENCEINSERTION, EscapeHtmlReference.class.getName());
        return engine;
    }
}
//end::clazz[]
