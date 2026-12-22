package io.micronaut.views.react

import io.micronaut.context.ApplicationContext
import io.micronaut.context.DefaultBeanContext
import io.micronaut.context.annotation.Replaces
import io.micronaut.context.annotation.Requires
import io.micronaut.context.env.DevelopmentMode
import io.micronaut.context.event.ApplicationEventListener
import io.micronaut.context.reload.ResourceKind
import io.micronaut.context.watch.ResourceChange
import io.micronaut.dev.livereload.LiveReloadTrigger
import io.micronaut.scheduling.io.watch.DefaultFileWatcher
import io.micronaut.scheduling.io.watch.FileChange
import io.micronaut.scheduling.io.watch.FileChangeBatch
import io.micronaut.scheduling.io.watch.FileWatcher
import io.micronaut.scheduling.io.watch.FileWatcherRegistration
import io.micronaut.scheduling.io.watch.event.FileChangedEvent
import io.micronaut.scheduling.io.watch.event.WatchEventType
import jakarta.inject.Singleton
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletionStage
import java.util.function.Function

/**
 * How a rebuild of the server bundle is noticed without {@code micronaut.io.watch.paths}: through the process's
 * file watcher, or the resource watch of a development context, and how it is handed to the development launcher's
 * LiveReload server.
 */
class ReactJSSourcesWatchSpec extends Specification {

    static final String SPEC = "ReactJSSourcesWatchSpec"

    @TempDir
    Path tempDir

    Path bundle

    void setup() {
        bundle = Files.writeString(tempDir.resolve("ssr-components.mjs"), "export default {}")
    }

    void "in development mode the directory of a bundle read from a file is registered with the file watcher, and a change reloads it once"() {
        given:
        ApplicationContext context = ApplicationContext.run(properties((DevelopmentMode.PROPERTY): true, fileWatcher: true))
        RecordingFileWatcher watcher = context.getBean(RecordingFileWatcher)
        ReactJSSources sources = context.getBean(ReactJSSources)
        RecordingListener listener = context.getBean(RecordingListener)

        when:
        sources.serverBundle()

        then: "only the bundle's own file in its directory"
        watcher.registrations.size() == 1
        watcher.registrations[0].root == tempDir.toRealPath() || watcher.registrations[0].root == tempDir
        watcher.registrations[0].includes == ["ssr-components.mjs"]
        !watcher.registrations[0].recursive

        when: "the rebuild is reported by the watcher, and again by a file changed event"
        Files.writeString(bundle, "export default { v: 2 }")
        watcher.registrations[0].listener.apply(new FileChangeBatch(bundle.parent, [new FileChange(bundle, WatchEventType.MODIFY)]))
        sources.onApplicationEvent(new FileChangedEvent(bundle, WatchEventType.MODIFY))

        then: "it reloads once"
        listener.generations == [1L]
        sources.serverBundle().characters.toString().contains("v: 2")

        cleanup:
        context.close()
    }

    void "outside development mode nothing is watched, though the application has a file watcher"() {
        given:
        ApplicationContext context = ApplicationContext.run(properties(fileWatcher: true))
        ReactJSSources sources = context.getBean(ReactJSSources)

        when:
        sources.serverBundle()

        then:
        !context.containsBean(ReactJSSourcesWatch)
        context.getBean(RecordingFileWatcher).registrations.isEmpty()
        !context.containsBean(ReactBrowserRefresh)
        // the production sources, which read the scripts once and watch nothing
        sources.getClass() == ReactJSSources
        !context.containsBean(DevelopmentReactJSSources)

        cleanup:
        context.close()
    }

    void "in development mode the launcher's report of a change under a resource root reloads the bundle"() {
        given:
        ApplicationContext context = ApplicationContext.run(properties((DevelopmentMode.PROPERTY): true))
        ReactJSSources sources = context.getBean(ReactJSSources)
        RecordingListener listener = context.getBean(RecordingListener)
        sources.serverBundle()

        when:
        Files.writeString(bundle, "export default { v: 3 }")
        notify(context, ResourceKind.STATIC, [bundle])

        then:
        listener.generations == [1L]
        sources.serverBundle().characters.toString().contains("v: 3")

        when: "an unrelated file"
        notify(context, ResourceKind.STATIC, [tempDir.resolve("other.css")])

        then:
        listener.generations == [1L]

        cleanup:
        context.close()
    }

    void "in development mode a later write before the dropped bundle is read again is a change too, and the same write reported twice is one"() {
        given:
        ApplicationContext context = ApplicationContext.run(properties((DevelopmentMode.PROPERTY): true))
        ReactJSSources sources = context.getBean(ReactJSSources)
        RecordingListener listener = context.getBean(RecordingListener)
        sources.serverBundle()

        when: "the bundler writes twice, and nothing reads the bundle in between"
        Files.writeString(bundle, "export default { v: 7 }")
        notify(context, ResourceKind.STATIC, [bundle])
        Files.writeString(bundle, "export default { v: 8 }")
        notify(context, ResourceKind.STATIC, [bundle])

        then: "the second write supersedes the first"
        listener.generations == [1L, 2L]

        when: "the second write is reported again, by another watch"
        sources.onApplicationEvent(new FileChangedEvent(bundle, WatchEventType.MODIFY))

        then:
        listener.generations == [1L, 2L]
        sources.serverBundle().characters.toString().contains("v: 8")

        when: "the bundler deletes its output, and the launcher reports the removal"
        Files.delete(bundle)
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.STATIC, [tempDir], [], [bundle], false))

        then: "the bundle is dropped, and reported again the deletion is one change"
        listener.generations == [1L, 2L, 3L]
        sources.onApplicationEvent(new FileChangedEvent(bundle, WatchEventType.DELETE))
        listener.generations == [1L, 2L, 3L]

        cleanup:
        context.close()
    }

    void "with LiveReload, the browser is refreshed once the new bundle is loaded, for a bundle among the launcher's other resources"() {
        given:
        ApplicationContext context = ApplicationContext.run(properties((DevelopmentMode.PROPERTY): true, liveReload: true))
        ReactJSSources sources = context.getBean(ReactJSSources)
        RecordingTrigger trigger = context.getBean(RecordingTrigger)
        sources.serverBundle()

        expect:
        context.getBean(ReactBrowserRefresh).isActive()

        when:
        Files.writeString(bundle, "export default { v: 4 }")
        notify(context, ResourceKind.OTHER, [bundle])

        then: "the bundle was loaded again before the browser was told"
        trigger.reloads == 1
        trigger.bundleWhenReloaded.contains("v: 4")

        when: "the same write is reported again, by another watch, after the bundle was loaded again"
        sources.onApplicationEvent(new FileChangedEvent(bundle, WatchEventType.MODIFY))

        then: "the file is as it was read: nothing is reloaded"
        trigger.reloads == 1

        when: "the bundle is half gone while the bundler writes it: loading it fails"
        Files.delete(bundle)
        notify(context, ResourceKind.OTHER, [bundle])

        then: "the browser is refreshed to show the failure"
        trigger.reloads == 2

        when: "the bundler finishes"
        Files.writeString(bundle, "export default { v: 6 }")
        notify(context, ResourceKind.OTHER, [bundle])

        then: "the write is reloaded, though nothing was cached"
        trigger.reloads == 3
        trigger.bundleWhenReloaded.contains("v: 6")

        when: "the server is off"
        trigger.enabled = false
        Files.writeString(bundle, "export default { v: 5 }")
        notify(context, ResourceKind.OTHER, [bundle])

        then:
        trigger.reloads == 3
        !context.getBean(ReactBrowserRefresh).isActive()

        cleanup:
        context.close()
    }

    void "with LiveReload, the launcher alone refreshes the browser for a bundle under its static or views roots, however the change is learnt"() {
        given:
        ApplicationContext context = ApplicationContext.run(properties((DevelopmentMode.PROPERTY): true, liveReload: true, fileWatcher: true))
        ReactJSSources sources = context.getBean(ReactJSSources)
        RecordingTrigger trigger = context.getBean(RecordingTrigger)
        RecordingListener listener = context.getBean(RecordingListener)
        RecordingFileWatcher watcher = context.getBean(RecordingFileWatcher)
        sources.serverBundle()

        when: "the launcher reports a rebuild under its static root: it reloads the page itself once the watches return"
        Files.writeString(bundle, "export default { v: 10 }")
        notify(context, ResourceKind.STATIC, [bundle])

        then: "the bundle is loaded by then, and no second reload is asked for"
        listener.generations == [1L]
        sources.@serverBundle.characters.toString().contains("v: 10")
        trigger.reloads == 0

        when: "under its views root"
        Files.writeString(bundle, "export default { v: 11 }")
        notify(context, ResourceKind.VIEWS, [bundle])

        then:
        listener.generations == [1L, 2L]
        sources.@serverBundle.characters.toString().contains("v: 11")
        trigger.reloads == 0

        when: "the process's file watcher reports the rebuild first: the launcher's own report follows, and refreshes"
        Files.writeString(bundle, "export default { v: 12 }")
        watcher.registrations[0].listener.apply(new FileChangeBatch(bundle.parent, [new FileChange(bundle, WatchEventType.MODIFY)]))
        notify(context, ResourceKind.STATIC, [bundle])

        then:
        listener.generations == [1L, 2L, 3L]
        sources.@serverBundle.characters.toString().contains("v: 12")
        trigger.reloads == 0

        cleanup:
        context.close()
    }

    void "with LiveReload, a bundle under a root of other resources nested in a static root is refreshed once, by the sources"() {
        given: "a static root holding a root of other resources, which holds the bundle"
        ApplicationContext context = ApplicationContext.run(properties((DevelopmentMode.PROPERTY): true, liveReload: true))
        ReactJSSources sources = context.getBean(ReactJSSources)
        RecordingTrigger trigger = context.getBean(RecordingTrigger)
        RecordingListener listener = context.getBean(RecordingListener)
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.STATIC, [tempDir.parent], [], [], true))
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.OTHER, [tempDir], [], [], true))
        sources.serverBundle()

        when: "the launcher reports the rebuild under the deepest root, as another resource, and refreshes no browser for it"
        Files.writeString(bundle, "export default { v: 20 }")
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.OTHER, [tempDir], [bundle], [], false))

        then: "the sources ask for the one refresh"
        listener.generations == [1L]
        sources.@serverBundle.characters.toString().contains("v: 20")
        trigger.reloads == 1

        cleanup:
        context.close()
    }

    void "with LiveReload, a deletion reported twice refreshes once, and the bundle written again refreshes again"() {
        given:
        ApplicationContext context = ApplicationContext.run(properties((DevelopmentMode.PROPERTY): true, liveReload: true))
        ReactJSSources sources = context.getBean(ReactJSSources)
        RecordingTrigger trigger = context.getBean(RecordingTrigger)
        RecordingListener listener = context.getBean(RecordingListener)
        sources.serverBundle()

        when: "the bundler deletes its output: loading the bundle fails"
        Files.delete(bundle)
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.OTHER, [tempDir], [], [bundle], false))

        then: "the browser is refreshed to show the failure"
        listener.generations == [1L]
        trigger.reloads == 1

        when: "another watch reports the same deletion, the file still missing"
        sources.onApplicationEvent(new FileChangedEvent(bundle, WatchEventType.DELETE))
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.OTHER, [tempDir], [], [bundle], false))

        then: "it is no change"
        listener.generations == [1L]
        trigger.reloads == 1

        when: "the bundler writes it again"
        Files.writeString(bundle, "export default { v: 13 }")
        notify(context, ResourceKind.OTHER, [bundle])

        then:
        listener.generations == [1L, 2L]
        trigger.reloads == 2
        trigger.bundleWhenReloaded.contains("v: 13")

        cleanup:
        context.close()
    }

    void "with LiveReload, a bundle outside the launcher's roots whose name has glob characters is watched as its own file, and refreshed for"() {
        given:
        Path literal = Files.writeString(tempDir.resolve("ssr[1].mjs"), "export default {}")
        Path publicRoot = Files.createDirectories(tempDir.resolve("public"))
        ApplicationContext context = ApplicationContext.run(properties((DevelopmentMode.PROPERTY): true, liveReload: true, fileWatcher: true,
            "micronaut.views.react.server-bundle-path": "file:" + literal))
        ReactJSSources sources = context.getBean(ReactJSSources)
        RecordingTrigger trigger = context.getBean(RecordingTrigger)
        RecordingFileWatcher watcher = context.getBean(RecordingFileWatcher)
        // the launcher's static root, which does not hold the bundle
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(ResourceKind.STATIC, [publicRoot], [], [], true))
        sources.serverBundle()

        expect: "the include is a glob matching the bundle's name, and only it"
        watcher.registrations.size() == 1
        String include = watcher.registrations[0].includes[0]
        FileSystems.default.getPathMatcher("glob:" + include).matches(Path.of("ssr[1].mjs"))
        !FileSystems.default.getPathMatcher("glob:" + include).matches(Path.of("ssr1.mjs"))

        when:
        Files.writeString(literal, "export default { v: 14 }")
        watcher.registrations[0].listener.apply(new FileChangeBatch(literal.parent, [new FileChange(literal, WatchEventType.MODIFY)]))

        then: "the launcher does not refresh for it: the browser is refreshed here"
        trigger.reloads == 1
        trigger.bundleWhenReloaded.contains("v: 14")

        cleanup:
        context.close()
    }

    private Map<String, Object> properties(Map<String, Object> more) {
        Map<String, Object> properties = new HashMap<>()
        properties.put("spec.name", SPEC)
        properties.put("micronaut.views.react.server-bundle-path", "file:" + bundle)
        more.each { k, v ->
            if (k == "fileWatcher") {
                properties.put("spec.file-watcher", v)
            } else if (k == "liveReload") {
                properties.put("spec.live-reload", v)
            } else {
                properties.put(k, v)
            }
        }
        return properties
    }

    private void notify(ApplicationContext context, ResourceKind kind, List<Path> changed) {
        ((DefaultBeanContext) context).notifyResourceChange(new ResourceChange(kind, [tempDir], changed, [], false))
    }

    @Singleton
    @Requires(property = "spec.name", value = SPEC)
    static class RecordingListener implements ApplicationEventListener<ReactJSSourcesChangedEvent> {
        final List<Long> generations = []

        @Override
        void onApplicationEvent(ReactJSSourcesChangedEvent event) {
            generations << event.generation()
        }
    }

    @Singleton
    @Requires(property = "spec.file-watcher", value = "true")
    @Replaces(DefaultFileWatcher)
    static class RecordingFileWatcher implements FileWatcher {
        final List<Map<String, Object>> registrations = []

        @Override
        FileWatcher.WatchRequest directory(Path root) {
            Map<String, Object> registration = [root: root, recursive: true, includes: [], excludes: []]
            return new FileWatcher.WatchRequest() {
                FileWatcher.WatchRequest recursive(boolean recursive) {
                    registration.recursive = recursive
                    return this
                }

                FileWatcher.WatchRequest include(String... globs) {
                    registration.includes.addAll(globs)
                    return this
                }

                FileWatcher.WatchRequest exclude(String... globs) {
                    registration.excludes.addAll(globs)
                    return this
                }

                FileWatcherRegistration watchAsync(Function<? super FileChangeBatch, ? extends CompletionStage<?>> listener) {
                    registration.listener = listener
                    registrations << registration
                    return new FileWatcherRegistration() {
                        Path root() { root }
                        boolean isActive() { true }
                        void close() {
                            // nothing to release: the registration only records the listener
                        }
                    }
                }
            }
        }

        @Override
        boolean isWatching(Path path) {
            return false
        }
    }

    @Singleton
    @Requires(property = "spec.live-reload", value = "true")
    static class RecordingTrigger implements LiveReloadTrigger {
        final ReactJSSources sources
        boolean enabled = true
        int reloads
        String bundleWhenReloaded

        RecordingTrigger(ReactJSSources sources) {
            this.sources = sources
        }

        @Override
        boolean isEnabled() {
            return enabled
        }

        @Override
        void reload() {
            reloads++
            // what is loaded at this moment, without loading it
            def loaded = sources.@serverBundle
            bundleWhenReloaded = loaded == null ? null : loaded.characters.toString()
        }

        @Override
        void reload(Path path) {
            reload()
        }

        @Override
        void reloadCss(Path stylesheet) {
            // the spec counts page reloads only
        }
    }
}
