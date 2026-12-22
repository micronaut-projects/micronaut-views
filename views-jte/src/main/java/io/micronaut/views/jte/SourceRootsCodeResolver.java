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

import gg.jte.CodeResolver;
import io.micronaut.context.watch.ResourceChange;
import io.micronaut.core.annotation.Internal;
import io.micronaut.views.ViewsSourceRoots;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The code resolver of development mode: a template under a {@link ViewsSourceRoots views source root} is read
 * from there, then from a deprecated dynamic source directory, then from the class path.
 *
 * <p>A template of the source roots is compiled again only once a change reports it: its last modification is a
 * stamp that {@link #changed(ResourceChange)} moves on, not the time of the file. On every render, jte compares the
 * stamps of a template and of the templates it uses with those it compiled them with, so an edited layout
 * recompiles the pages that use it.</p>
 *
 * @author graemerocher
 * @since 6.4.0
 */
@Internal
final class SourceRootsCodeResolver implements CodeResolver {

    private final ViewsSourceRoots sourceRoots;
    private final @Nullable Path dynamicSource;
    private final CodeResolver classPath;
    private final Map<String, Long> stamps = new ConcurrentHashMap<>();
    // the time of a file of the dynamic source directory when its stamp was last moved on: a template whose stamp a
    // change moved, once it went from the source roots, follows the time of that file from then on
    private final Map<String, Long> dynamicTimes = new ConcurrentHashMap<>();
    // the times of the files of the dynamic source directory jte has read, as of the last refresh
    private final Map<String, Long> fileTimes = new ConcurrentHashMap<>();
    // jte recompiles a template when a stamp is later than the one it compiled with, so the stamps of changes
    // start after any time of a file, which the dynamic source directory still reports
    private final AtomicLong stamp = new AtomicLong(1L << 62);
    // where each template was last read from: when that changes, as when the dynamic source directory gains a template
    // that was compiled from the class path, its stamp moves on, so that jte compiles it from where it is read now
    private final Map<String, Origin> origins = new ConcurrentHashMap<>();

    /**
     * @param sourceRoots The views source roots
     * @param dynamicSource The source directory of the deprecated dynamic mode, read after the source roots
     * @param classPath The resolver of the class path
     */
    SourceRootsCodeResolver(ViewsSourceRoots sourceRoots, @Nullable Path dynamicSource, CodeResolver classPath) {
        this.sourceRoots = sourceRoots;
        this.dynamicSource = dynamicSource == null ? null : dynamicSource.toAbsolutePath().normalize();
        this.classPath = classPath;
    }

    /**
     * @param name The template name, such as {@code home.jte}
     * @return Whether the template is read from a source directory rather than the class path
     */
    boolean isSource(String name) {
        if (ViewsSourceRoots.climbsOut(name)) {
            return false;
        }
        return sourceRoots.resolve(name, null).isPresent() || dynamicFile(name).isPresent();
    }

    /**
     * @return Whether templates of a deprecated dynamic source directory are read, which follow the time of their
     * files rather than the changes
     */
    boolean followsFileTimes() {
        return dynamicSource != null;
    }

    /**
     * @return Whether a file of the dynamic source directory that jte has read changed since the last refresh
     */
    boolean fileTimesChanged() {
        if (dynamicSource == null) {
            return false;
        }
        for (Map.Entry<String, Long> time : fileTimes.entrySet()) {
            if (fileTime(time.getKey()) != time.getValue()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Has jte see the times the files of the dynamic source directory have now, rather than those of the last
     * refresh, so that it compiles those that changed again.
     */
    void refreshFileTimes() {
        if (dynamicSource != null) {
            // every name whose time is followed has an origin too: both are taken again from one look at its file
            refreshOrigins();
        }
    }

    /**
     * Stops following a template that none of the source directories nor the class path has, as a lookup found:
     * the times of such names are not looked at on every render.
     *
     * @param name The template name
     */
    void forget(String name) {
        fileTimes.remove(name);
        origins.remove(name);
    }

    /**
     * Has every template jte has seen read from where it is read now, as of this refresh or change, and moves the
     * stamp of each that moved, so that jte compiles it from there. Between two refreshes, the origin, as the time,
     * of a template stays as it was: a template compiled from the class path does not switch to a file that appears
     * in the middle of a render.
     */
    private void refreshOrigins() {
        for (Map.Entry<String, Origin> entry : origins.entrySet()) {
            String name = entry.getKey();
            Observation seen = observe(name);
            if (dynamicSource != null) {
                fileTimes.put(name, seen.time());
            }
            if (seen.origin() != entry.getValue()) {
                entry.setValue(seen.origin());
                // the template is read from elsewhere now: compiled again from there, whatever the time of its file
                stamps.put(name, stamp.incrementAndGet());
                dynamicTimes.remove(name);
            }
        }
    }

    /**
     * Where a template is read from, and the time of its file in the dynamic source directory, from one look at that
     * file: a file that appears or goes in between cannot pair the class path with the time of a new file, which
     * the next poll would take for unchanged, nor the dynamic source with no time.
     *
     * @param name The template name
     * @return Where it is read from and the time of its dynamic file, 0 if there is none
     */
    private Observation observe(String name) {
        OptionalLong time = dynamicTime(name);
        Origin origin;
        if (sourceRoots.resolve(name, null).isPresent()) {
            origin = Origin.SOURCE_ROOTS;
        } else {
            origin = time.isPresent() ? Origin.DYNAMIC_SOURCE : Origin.CLASS_PATH;
        }
        return new Observation(origin, time.orElse(0L));
    }

    /**
     * Moves the stamp of every template a change reports, so that jte compiles it, and the templates that use
     * it, again on their next render.
     *
     * @param change The change
     */
    void changed(ResourceChange change) {
        List<Path> paths = new ArrayList<>(change.changed().size() + change.removed().size());
        paths.addAll(change.changed());
        paths.addAll(change.removed());
        // a configured source root may lie below a watched root: the name is relative to every root holding the file
        Set<Path> roots = new LinkedHashSet<>();
        for (Path root : sourceRoots.roots()) {
            roots.add(root.toAbsolutePath().normalize());
        }
        for (Path root : change.roots()) {
            roots.add(root.toAbsolutePath().normalize());
        }
        for (Path path : paths) {
            Path file = path.toAbsolutePath().normalize();
            long next = stamp.incrementAndGet();
            for (Path root : roots) {
                if (file.startsWith(root) && !file.equals(root)) {
                    stamps.put(root.relativize(file).toString().replace('\\', '/'), next);
                }
            }
        }
        // a template added to the source roots, or gone from them, is read from elsewhere from now on
        refreshOrigins();
    }

    @Override
    public @Nullable String resolve(String name) {
        if (ViewsSourceRoots.climbsOut(name)) {
            // neither a source directory nor the class path is read above the views folder
            return null;
        }
        // read from where the template is read from as of the last refresh or change, once jte has its time, so that
        // the source jte compiles and the time it compiles it at come from the same place
        Origin origin = origins.get(name);
        Optional<Path> source;
        if (origin == null) {
            source = sourceRoots.resolve(name, null).or(() -> dynamicFile(name));
        } else {
            source = switch (origin) {
                case SOURCE_ROOTS -> sourceRoots.resolve(name, null);
                case DYNAMIC_SOURCE -> dynamicFile(name);
                case CLASS_PATH -> Optional.empty();
            };
        }
        if (source.isPresent()) {
            try {
                return Files.readString(source.get(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException("Could not read template " + source.get(), e);
            }
        }
        return classPath.resolve(name);
    }

    @Override
    public long getLastModified(String name) {
        if (ViewsSourceRoots.climbsOut(name)) {
            return 0L;
        }
        // where the template is read from as of the last refresh or change, which moves the stamp of one that moved;
        // looked up the first time only, so that it does not change within a render
        Origin origin = origins.get(name);
        if (origin == null) {
            Observation seen = observe(name);
            origin = seen.origin();
            origins.put(name, origin);
            if (dynamicSource != null) {
                // a file added to the dynamic source directory later takes over from the class path: its time, none
                // now, is followed too, so that it is compiled before a render rather than within one
                fileTimes.put(name, seen.time());
            }
        }
        if (origin == Origin.DYNAMIC_SOURCE) {
            // not watched: jte follows the time of the file, as the dynamic mode did; the time as of the last
            // refresh, which SourceTemplates makes before it compiles
            return dynamicLastModified(name, fileTimes.getOrDefault(name, 0L));
        }
        // a template of the source roots, or one compiled from the class path, keeps its stamp until a change moves it
        return stamps.getOrDefault(name, 0L);
    }

    @Override
    public boolean exists(String name) {
        if (ViewsSourceRoots.climbsOut(name)) {
            return false;
        }
        return isSource(name) || classPath.exists(name);
    }

    /**
     * The last modification of a template of the dynamic source directory: the time of its file, unless a change
     * moved its stamp past any time, as for a template that went from the source roots. The stamp is then moved on
     * whenever the time of the file changes, so that each edit of the file is compiled again.
     *
     * @param name The template name
     * @param time The time of its file as of the last refresh
     * @return The last modification
     */
    private long dynamicLastModified(String name, long time) {
        Long moved = stamps.get(name);
        if (moved == null) {
            return time;
        }
        Long seen = dynamicTimes.put(name, time);
        if (seen != null && seen != time) {
            long next = stamp.incrementAndGet();
            stamps.put(name, next);
            return next;
        }
        return moved;
    }

    /**
     * @param name The template name
     * @return The time of its file in the dynamic source directory, or 0 if the directory does not hold it
     */
    private long fileTime(String name) {
        return dynamicTime(name).orElse(0L);
    }

    /**
     * @param name The template name
     * @return The time of its file in the dynamic source directory, if the directory holds it
     */
    private OptionalLong dynamicTime(String name) {
        Optional<Path> file = dynamicFile(name);
        if (file.isEmpty()) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(Files.getLastModifiedTime(file.get()).toMillis());
        } catch (IOException e) {
            // gone since
            return OptionalLong.empty();
        }
    }

    /**
     * A template of the dynamic source directory: never one above it, whether named so or reached through a link out
     * of it.
     *
     * @param name The template name
     * @return Its file, if the directory holds it
     */
    private Optional<Path> dynamicFile(String name) {
        Path root = dynamicSource;
        if (root == null || ViewsSourceRoots.climbsOut(name)) {
            return Optional.empty();
        }
        Path file = root.resolve(name).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return file.toRealPath().startsWith(root.toRealPath()) ? Optional.of(file) : Optional.empty();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /**
     * Where a template is read from.
     */
    private enum Origin {
        SOURCE_ROOTS,
        DYNAMIC_SOURCE,
        CLASS_PATH
    }

    /**
     * Where a template is read from, with the time of its dynamic file, as one look found them.
     *
     * @param origin Where it is read from
     * @param time The time of its file in the dynamic source directory, 0 if there is none
     */
    private record Observation(Origin origin, long time) {
    }
}
