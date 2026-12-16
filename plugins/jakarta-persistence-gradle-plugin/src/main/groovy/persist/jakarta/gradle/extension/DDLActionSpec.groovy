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

import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import persistence.tools.SchemaExporter

import javax.inject.Inject

/**
 * Configuration specification for a single DDL export action ({@code create}, {@code drop}, or {@code both}).
 *
 * @since 1.10.0
 */
abstract class DDLActionSpec {

    /**
     * The schema export action type represented by this specification.
     */
    final SchemaExporter.Action exportAction

    /**
     * The destination SQL script file name (e.g., {@code "create.sql"}, {@code "drop.sql"}).
     *
     * @return The lazy property tracking the output file name.
     */
    abstract Property<String> getFileName()

    /**
     * Optional SQL statement delimiter (e.g., {@code ';'}, {@code '/'}, or {@code 'GO'}).
     * <p>
     * Overrides the global delimiter configured on {@link DDLExtension#getDelimiter()} for this action.
     * </p>
     *
     * @return The lazy property tracking the SQL statement delimiter.
     * @since 1.12.0
     */
    @Input
    @Optional
    abstract Property<String> getDelimiter()

    /**
     * Optional SQL header comment prepended to generated DDL scripts.
     * <p>
     * Multi-line strings are automatically prefixed with {@code "-- "} per line
     * unless already formatted as SQL comments. Overrides the global header
     * comment configured on {@link DDLExtension#getHeaderComment()} for this action.
     * </p>
     *
     * @return The lazy property tracking the optional SQL header comment.
     * @since 1.12.0
     */
    @Input
    @Optional
    abstract Property<String> getHeaderComment()
    /**
     * Action-specific vendor settings forwarded to {@link persistence.tools.spi.SchemaExporterFactory}.
     * Entries with the same key override global {@code ddl.settings} values.
     *
     * @return The lazy map property tracking action-level settings.
     */
    abstract MapProperty<String, Object> getSettings()

    /**
     * Creates a new DDL action specification for the given export action with default file name conventions.
     *
     * @param exportAction The export action type.
     */
    @Inject
    DDLActionSpec(SchemaExporter.Action exportAction) {
        this.exportAction = exportAction
        this.settings.convention([:])

        switch (exportAction) {
            case SchemaExporter.Action.CREATE:
                this.fileName.convention("create.sql")
                break
            case SchemaExporter.Action.DROP:
                this.fileName.convention("drop.sql")
                break
            case SchemaExporter.Action.BOTH:
                this.fileName.convention("drop-and-create.sql")
                break
        }
    }

    /**
     * Appends a single action-specific provider setting entry (overrides global {@code ddl.settings}).
     *
     * @param key   The vendor setting key.
     * @param value The vendor setting value.
     */
    void setting(String key, Object value) {
        this.settings.put(key, value)
    }

}
