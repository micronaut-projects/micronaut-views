//tag::clazz[]
import { BeanCreatedEvent, BeanCreatedEventListener } from "java:io.micronaut.context.event";
import { Singleton } from "java:jakarta.inject";
import { VelocityEngine } from "java:org.apache.velocity.app";
import { RuntimeConstants } from "java:org.apache.velocity.runtime";

@Singleton
export class HtmlEscapingListener implements BeanCreatedEventListener<VelocityEngine> {

    onCreated(event: BeanCreatedEvent<VelocityEngine>): VelocityEngine {
        const engine = event.getBean();
        engine.setProperty(RuntimeConstants.EVENTHANDLER_REFERENCEINSERTION,
            "org.apache.velocity.app.event.implement.EscapeHtmlReference");
        return engine;
    }
}
//end::clazz[]
