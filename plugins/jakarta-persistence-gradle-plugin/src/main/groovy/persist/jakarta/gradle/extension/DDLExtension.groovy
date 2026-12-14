/*
 * Copyright 2024-2026 JPersist
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package persist.jakarta.gradle.extension

import groovy.transform.PackageScope
import org.gradle.api.Action
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Internal
import persistence.tools.SchemaExporter

import javax.inject.Inject

/**
 * Nested DSL extension for offline build-time SQL DDL script generation.
 * <p>
 * Configurable via {@code persistence.<sourceSet>.ddl { ... }}. Allows teams
 * to export deterministic {@code CREATE}, {@code DROP}, or combined DDL scripts
 * directly from compiled JPA entities without requiring a live database server.
 * </p>
 *
 * @since 1.10.0
 */
abstract class DDLExtension {

    /**
     * Target database dialects / vendor aliases (e.g., {@code ['postgres', 'oracle', 'h2']}
     * or full dialect class names). When empty, no DDL tasks execute.
     *
     * @return The lazy set property tracking configured target database dialect names or vendor aliases.
     */
    abstract SetProperty<String> getDialects()

    /**
     * Root destination directory where per-dialect DDL folders are written.
     * Defaults to {@code build/generated/ddl/<sourceSet>}.
     *
     * @return The lazy directory property tracking the root DDL output directory.
     */
    abstract DirectoryProperty getOutputDir()

    /**
     * Optional relative sub-folder placed under {@code <outputDir>/<dialect>/}
     * (e.g., {@code baseDir = 'schema'} produces {@code build/generated/ddl/main/postgres/schema/create.sql}).
     *
     * @return The lazy property tracking the optional relative sub-folder.
     */
    abstract Property<String> getBaseDir()

    /**
     * Optional SQL statement delimiter (e.g., {@code ';'}, {@code '/'}, or {@code 'GO'}).
     * <p>
     * Acts as the default delimiter; an action-specific value from
     * {@link DDLActionSpec#getDelimiter()} takes precedence.
     * </p>
     *
     * @return The lazy property tracking the SQL statement delimiter.
     * @since 1.12.0
     */
    abstract Property<String> getDelimiter()

    /**
     * Optional SQL header comment prepended to generated DDL scripts.
     * <p>
     * Multi-line strings are automatically prefixed with {@code "-- "} per line
     * unless already formatted as SQL comments. Acts as the default header;
     * an action-specific value from {@link DDLActionSpec#getHeaderComment()}
     * takes precedence.
     * </p>
     *
     * @return The lazy property tracking the optional SQL header comment.
     * @since 1.12.0
     */
    abstract Property<String> getHeaderComment()

    /**
     * Global vendor-specific configuration settings forwarded to {@link persistence.tools.spi.SchemaExporterFactory}
     * (merged with per-action overrides).
     *
     * @return The lazy map property tracking global vendor-specific exporter settings.
     */
    abstract MapProperty<String, Object> getSettings()

    private final ObjectFactory objects
    private final Map<String, DDLActionSpec> actionSpecs = new LinkedHashMap<>()

    /**
     * Creates a new instance of {@link DDLExtension} with default convention values.
     *
     * @param objects The injected Gradle object factory.
     */
    @Inject
    DDLExtension(ObjectFactory objects) {
        this.objects = objects
        this.dialects.convention([] as Set<String>)
        this.settings.convention([:])
    }

    /**
     * Returns an unmodifiable view of all registered DDL action specifications,
     * keyed by action identifier ({@code "create"}, {@code "drop"}, or {@code "both"}).
     *
     * @return An unmodifiable map of registered {@link DDLActionSpec} instances.
     * @since 1.12.0
     */
    @Internal
    Map<String, DDLActionSpec> getRegisteredSpecs() {
        return Collections.unmodifiableMap(actionSpecs)
    }

    /**
     * Configures the DDL export actions using a nested {@code actions { ... }} DSL block.
     *
     * @param action The configuration action receiving the {@link DDLActionContainer} DSL builder.
     */
    void actions(Action<? super DDLActionContainer> action) {
        action.execute(objects.newInstance(DDLActionContainer, this))
    }

    /**
     * Convenience helper to register a single target dialect or vendor alias.
     *
     * @param dialectName The dialect name, class name, or vendor alias to add.
     */
    void dialect(String dialectName) {
        if (dialectName != null && !dialectName.trim().isEmpty()) {
            this.dialects.add(dialectName.trim())
        }
    }

    /**
     * Convenience DSL helper to add multiple dialect tokens to {@link #getDialects()}.
     *
     * @param dialects One or more dialect aliases or fully-qualified class names.
     */
    void dialects(String... dialects) {
        if (dialects != null && dialects.length > 0) {
            dialects.each { dialect(it) }
        }
    }

    /**
     * Convenience helper to add a single global vendor-specific setting entry.
     *
     * @param key   The global vendor setting key.
     * @param value The global vendor setting value.
     */
    void setting(String key, Object value) {
        this.settings.put(key, value)
    }

    /**
     * Registers or retrieves the {@link DDLActionSpec} associated with the given
     * action key and export action type.
     *
     * @param key          The action identifier key ({@code "create"}, {@code "drop"}, or {@code "both"}).
     * @param exportAction The {@link SchemaExporter.Action} enum value corresponding to the action.
     * @return The existing or newly instantiated {@link DDLActionSpec}.
     * @since 1.12.0
     */
    @PackageScope
    DDLActionSpec registerAction(String key, SchemaExporter.Action exportAction) {
        def objects = this.objects
        return actionSpecs.computeIfAbsent(key) { objects.newInstance(DDLActionSpec, exportAction) }
    }

}
