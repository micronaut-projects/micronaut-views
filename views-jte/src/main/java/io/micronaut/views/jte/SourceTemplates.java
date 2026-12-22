/*
 * Copyright 2017-2026 original authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.micronaut.views.jte;

import gg.jte.TemplateEngine;
import gg.jte.TemplateOutput;
import io.micronaut.context.watch.ResourceChange;
import io.micronaut.core.annotation.Internal;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The templates of development mode, which jte compiles at runtime, rendered so that no template is compiled
 * while another renders.
 *
 * <p>jte compiles a template on its first render, and again after a change, together with every template it uses,
 * into one class directory, writing each class file in place, and only one compilation of a given template runs at
 * a time. A template loads the classes of the templates it uses lazily, as it renders, from that directory. Pages
 * that share a layout therefore compile it at the same time on their first renders, after a restart for example,
 * and one page can load the layout's class while another compilation writes it: {@code ClassFormatError: Truncated
 * class file}, or the class of the layout of another compilation.</p>
 *
 * <p>Here a template is compiled, if it needs to be, and rendered under one lock, which the engine's class directory,
 * of its own, needs no other: no class file is written while a template renders, and the classes a render loads all
 * come from the compilation it started with. A template rendered within the render of another, on the same thread,
 * takes the lock again and sees what the outer render saw: the times of the files of a deprecated dynamic source
 * directory, which no change reports, are only looked at when no render is under way on the thread, and a change
 * waits for the render to end. Renders of development mode take turns, which their output buffers keep short.</p>
 *
 * @author graemerocher
 * @since 6.4.0
 */
@Internal
final class SourceTemplates {

    private final TemplateEngine engine;
    private final SourceRootsCodeResolver resolver;
    private final ReentrantLock lock = new ReentrantLock();
    // whether a template exists, since the last change, and if it does, it is compiled with every template it uses;
    // read and written under the lock only
    private final Map<String, Boolean> resolved = new HashMap<>();

    /**
     * @param engine The engine that compiles the templates of the resolver
     * @param resolver The resolver of the templates
     */
    SourceTemplates(TemplateEngine engine, SourceRootsCodeResolver resolver) {
        this.engine = engine;
        this.resolver = resolver;
    }

    /**
     * @param name The template name, such as {@code home.jte}
     * @return Whether the template is read from a source directory rather than the class path
     */
    boolean isSource(String name) {
        return resolver.isSource(name);
    }

    /**
     * @param name The template name
     * @return Whether the template exists, which compiles it
     */
    boolean hasTemplate(String name) {
        lock.lock();
        try {
            followFileTimes();
            Boolean exists = resolved.get(name);
            if (exists != null) {
                return exists;
            }
            boolean found = engine.hasTemplate(name);
            if (found || !resolver.followsFileTimes()) {
                resolved.put(name, found);
            } else {
                // a file may appear in the dynamic source directory, which no change reports: the next lookup looks
                // again, and until then the time of a template that is not there is not followed
                resolver.forget(name);
            }
            return found;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Renders a template, compiling it first if it needs to be.
     *
     * @param name The template name
     * @param model The model
     * @param output The output
     */
    void render(String name, Map<String, Object> model, TemplateOutput output) {
        lock.lock();
        try {
            followFileTimes();
            if (!Boolean.TRUE.equals(resolved.get(name))) {
                engine.prepareForRendering(name);
                resolved.put(name, true);
            }
            // under the lock, the templates the render loads stay those of its compilation until it ends
            engine.render(name, model, output);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Passes a change to the resolver, which has jte compile the templates it reports again.
     *
     * @param change The change
     */
    void changed(ResourceChange change) {
        lock.lock();
        try {
            resolver.changed(change);
            resolved.clear();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Runs the cleanup of the engine's class directory once no render is under way, so that no render loses a class
     * file it has yet to load.
     *
     * @param cleanup The cleanup
     */
    void close(Runnable cleanup) {
        lock.lock();
        try {
            resolved.clear();
            cleanup.run();
        } finally {
            lock.unlock();
        }
    }

    /**
     * Forgets what is compiled once a file of the dynamic source directory changed, which no change reports, and
     * has jte see the new times then. Within a render, on the thread that renders, nothing is refreshed: the times,
     * and so the classes, stay those the outer render started with.
     */
    private void followFileTimes() {
        if (lock.getHoldCount() == 1 && resolver.followsFileTimes() && resolver.fileTimesChanged()) {
            resolver.refreshFileTimes();
            resolved.clear();
        }
    }
}
