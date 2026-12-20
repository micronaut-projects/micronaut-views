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
package io.micronaut.views.thymeleaf;

import io.micronaut.core.annotation.Internal;
import io.micronaut.views.ViewsSourceRoots;
import org.jspecify.annotations.Nullable;
import org.thymeleaf.IEngineConfiguration;
import org.thymeleaf.exceptions.TemplateInputException;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresource.FileTemplateResource;
import org.thymeleaf.templateresource.ITemplateResource;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

/**
 * The template resolver of development mode: a template found under a {@link ViewsSourceRoots views source root}
 * is read from there, so that an edit is rendered without a copy step; any other is read from the class path.
 *
 * @author graemerocher
 */
@Internal
final class SourceRootsTemplateResolver extends ClassLoaderTemplateResolver {

    private final ViewsSourceRoots sourceRoots;

    /**
     * @param sourceRoots The source roots
     * @param classLoader The class loader of the class path
     */
    SourceRootsTemplateResolver(ViewsSourceRoots sourceRoots, ClassLoader classLoader) {
        super(classLoader);
        this.sourceRoots = sourceRoots;
    }

    @Override
    protected ITemplateResource computeTemplateResource(IEngineConfiguration configuration,
                                                        String ownerTemplate,
                                                        String template,
                                                        String resourceName,
                                                        String characterEncoding,
                                                        Map<String, Object> templateResolutionAttributes) {
        String relative = relativeToPrefix(resourceName);
        if (relative != null) {
            if (ViewsSourceRoots.climbsOut(relative)) {
                // neither a source root nor the class path is read above the views folder
                throw new TemplateInputException("Template [" + template + "] is not in the views folder");
            }
            Optional<Path> source = sourceRoots.resolve(relative, null);
            if (source.isPresent()) {
                return new FileTemplateResource(source.get().toFile(), characterEncoding);
            }
        }
        return super.computeTemplateResource(configuration, ownerTemplate, template, resourceName, characterEncoding, templateResolutionAttributes);
    }

    /**
     * Finds a template under the source roots where this resolver reads it: its resource name as the resolver
     * computes it, with the suffix applied as the resolver applies it, such as {@code invoice.v2.html} for
     * {@code invoice.v2}, whose extension is none Thymeleaf recognizes.
     *
     * @param template The template name
     * @return The file, if a source root holds it
     */
    Optional<Path> findInSourceRoots(String template) {
        String relative = relativeToPrefix(resourceName(template));
        if (relative == null || ViewsSourceRoots.climbsOut(relative)) {
            return Optional.empty();
        }
        return sourceRoots.resolve(relative, null);
    }

    /**
     * The resource name this resolver reads a template from, on the class path as under a source root: the prefix,
     * the template, and the suffix as the resolver applies it, such as {@code views/layout.xml} for
     * {@code layout.xml}, whose extension Thymeleaf recognizes, and {@code views/invoice.v2.html} for
     * {@code invoice.v2}.
     *
     * @param template The template name
     * @return The resource name
     */
    String resourceName(String template) {
        return computeResourceName(null, null, template, getPrefix(), getSuffix(), getForceSuffix(),
            getTemplateAliases(), null);
    }

    /**
     * @param resourceName A resource name: the prefix, which is the views folder, then the template and the suffix
     * @return The name without the prefix, or null for a name that does not start with it
     */
    private @Nullable String relativeToPrefix(String resourceName) {
        String prefix = getPrefix();
        if (prefix == null) {
            return resourceName;
        }
        return resourceName.startsWith(prefix) ? resourceName.substring(prefix.length()) : null;
    }
}
