# tag::clazz[]
from jakarta.inject import Singleton
from micronaut.context.event import BeanCreatedEvent, BeanCreatedEventListener
from org.apache.velocity.app import VelocityEngine
from org.apache.velocity.runtime import RuntimeConstants


@Singleton
class HtmlEscapingListener(BeanCreatedEventListener[VelocityEngine]):

    def onCreated(self, event: BeanCreatedEvent[VelocityEngine]) -> VelocityEngine:
        engine = event.getBean()
        engine.setProperty(RuntimeConstants.EVENTHANDLER_REFERENCEINSERTION,
                           "org.apache.velocity.app.event.implement.EscapeHtmlReference")
        return engine
# end::clazz[]
