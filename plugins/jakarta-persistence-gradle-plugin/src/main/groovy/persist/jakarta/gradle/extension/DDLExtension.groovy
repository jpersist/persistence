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

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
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
     * Controls whether the {@code generatePersistenceDDL} task executes for this source set.
     * <p>
     * Defaults to {@code false} (opt-in) so builds without a configured target SQL dialect
     * do not generate unexpected DDL files unless requested.
     * </p>
     *
     * @return The lazy boolean property controlling DDL generation execution.
     */
    @Input
    abstract Property<Boolean> getEnabled()

    /**
     * Defines the scope of DDL statements to export ({@code CREATE}, {@code DROP}, or {@code BOTH}).
     * <p>
     * Defaults to {@link SchemaExporter.Action#CREATE}.
     * </p>
     *
     * @return The lazy property tracking the schema export action type.
     */
    @Input
    abstract Property<SchemaExporter.Action> getAction()

    /**
     * Destination directory where generated SQL DDL scripts ({@code create.sql}, {@code drop.sql},
     * or {@code ddl.sql}) are written.
     * <p>
     * Defaults to {@code build/generated/ddl/<sourceSet>}.
     * </p>
     *
     * @return The lazy directory property tracking the DDL output directory.
     */
    @Internal
    abstract DirectoryProperty getOutputDir()

    /**
     * Output SQL script file name written inside {@link #getOutputDir()}.
     * <p>
     * Defaults to {@code "schema.sql"}.
     * </p>
     *
     * @return The lazy string property tracking the output SQL script file name.
     */
    @Input
    abstract Property<String> getFileName()

    /**
     * Vendor-specific configuration settings forwarded to {@link persistence.tools.spi.SchemaExporterFactory}
     * (e.g., {@code hibernate.dialect}, {@code hibernate.default_schema}, {@code hibernate.format_sql}).
     *
     * @return The lazy map property tracking vendor-specific exporter settings.
     */
    @Optional
    @Input
    abstract MapProperty<String, Object> getSettings()

    /**
     * Creates a new instance of {@link DDLExtension} with default convention values.
     */
    @Inject
    DDLExtension() {
        this.enabled.convention(false)
        this.action.convention(SchemaExporter.Action.CREATE)
        this.fileName.convention("schema.sql")
        this.settings.convention([:])
    }

    /**
     * Convenience helper allowing Groovy/Kotlin DSL scripts to set the export action via a String
     * (e.g., {@code action 'CREATE'}, {@code 'DROP'}, or {@code 'BOTH'}).
     *
     * @param actionName The export action name to parse into {@link SchemaExporter.Action}.
     */
    void action(String actionName) {
        if (actionName != null) {
            this.action.set(SchemaExporter.Action.valueOf(actionName.trim().toUpperCase(Locale.ROOT)))
        }
    }

    /**
     * Convenience helper allowing enum assignment via method call syntax
     * (e.g., {@code action SchemaExporter.Action.CREATE}).
     *
     * @param action The schema exporter action enum value.
     */
    void action(SchemaExporter.Action action) {
        this.action.set(action)
    }

    /**
     * Convenience helper to add a single vendor-specific setting entry.
     *
     * @param key   The vendor setting key.
     * @param value The vendor setting value.
     */
    void setting(String key, Object value) {
        this.settings.put(key, value)
    }

}
