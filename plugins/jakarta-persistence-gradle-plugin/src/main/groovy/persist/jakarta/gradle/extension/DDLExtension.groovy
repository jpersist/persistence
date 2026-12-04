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
import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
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
     * Per-action output configuration ({@code create}, {@code drop}, {@code both}).
     */
    final Actions actions

    /**
     * Global vendor-specific configuration settings forwarded to {@link persistence.tools.spi.SchemaExporterFactory}
     * (merged with per-action overrides).
     *
     * @return The lazy map property tracking global vendor-specific exporter settings.
     */
    abstract MapProperty<String, Object> getSettings()

    /**
     * Creates a new instance of {@link DDLExtension} with default convention values.
     *
     * @param objects The injected Gradle object factory.
     */
    @Inject
    DDLExtension(ObjectFactory objects) {
        this.dialects.convention([] as Set<String>)
        this.actions = objects.newInstance(Actions)
        this.settings.convention([:])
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
     * Configures per-action DDL script options ({@code create}, {@code drop}, {@code both}).
     *
     * @param action The configuration action to configure {@link Actions}.
     */
    void actions(Action<? super Actions> action) {
        action.execute(actions)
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
     * Container block configuring per-action DDL script outputs and optional base subdirectory.
     *
     * @since 1.10.0
     */
    abstract static class Actions {

        /**
         * Mapping of supported action names to their corresponding {@link SchemaExporter.Action} enum values.
         */
        private static final Map<String, SchemaExporter.Action> SUPPORTED_ACTIONS = [
            create: SchemaExporter.Action.CREATE,
            drop  : SchemaExporter.Action.DROP,
            both  : SchemaExporter.Action.BOTH
        ]

        /**
         * The injected Gradle object factory.
         *
         * @return The injected object factory.
         */
        @Inject
        abstract ObjectFactory getObjects()

        /**
         * Internal map storing registered action specifications keyed by normalized action name.
         */
        private final Map<String, DDLActionSpec> specs = new LinkedHashMap<>()

        /**
         * Registers (or retrieves) and configures the {@code create} DDL action specification.
         *
         * @param action The configuration action for the {@code create} action specification.
         */
        void create(Action<? super DDLActionSpec> action) {
            configureAction('create', action)
        }

        /**
         * Registers (or retrieves) and configures the {@code drop} DDL action specification.
         *
         * @param action The configuration action for the {@code drop} action specification.
         */
        void drop(Action<? super DDLActionSpec> action) {
            configureAction('drop', action)
        }

        /**
         * Registers (or retrieves) and configures the {@code both} ({@code drop-and-create}) DDL action specification.
         *
         * @param action The configuration action for the {@code both} action specification.
         */
        void both(Action<? super DDLActionSpec> action) {
            configureAction('both', action)
        }

        /**
         * Registers (or retrieves) an action specification by key ({@code "create"}, {@code "drop"}, or {@code "both"})
         * without requiring a configuration closure.
         *
         * @param key The action key ({@code "create"}, {@code "drop"}, or {@code "both"}).
         * @return The registered or existing {@link DDLActionSpec}.
         * @throws InvalidUserDataException If the action key is not supported.
         */
        DDLActionSpec register(String key) {
            String normalized = key?.trim()?.toLowerCase(Locale.ROOT)
            SchemaExporter.Action resolved = SUPPORTED_ACTIONS.get(normalized)
            if (resolved == null) {
                throw new InvalidUserDataException(
                    "Unsupported DDL action '${key}'. Supported actions are: ${SUPPORTED_ACTIONS.keySet().join(', ')}."
                )
            }
            return specs.computeIfAbsent(normalized) {
                objects.newInstance(DDLActionSpec, resolved)
            }
        }

        /**
         * Configures an action specification by key.
         *
         * @param key    The action key.
         * @param action The configuration action.
         */
        @PackageScope
        void configureAction(String key, Action<? super DDLActionSpec> action) {
            DDLActionSpec spec = register(key)
            if (action != null) {
                action.execute(spec)
            }
        }

        /**
         * Returns an unmodifiable view of the explicitly registered action specifications keyed by
         * {@code "create"}, {@code "drop"}, or {@code "both"}.
         *
         * @return An unmodifiable map of registered {@link DDLActionSpec} instances keyed by action name.
         */
        Map<String, DDLActionSpec> getRegisteredSpecs() {
            return Collections.unmodifiableMap(specs)
        }

    }

}
