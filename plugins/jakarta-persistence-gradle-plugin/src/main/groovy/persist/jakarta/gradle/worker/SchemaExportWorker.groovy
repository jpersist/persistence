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

package persist.jakarta.gradle.worker

import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.logging.Logger
import org.gradle.api.logging.Logging
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.workers.WorkAction
import org.gradle.workers.WorkParameters
import persist.jakarta.gradle.util.PersistenceServiceResolver
import persistence.tools.SchemaExporter
import persistence.tools.spi.SchemaExporterFactory

/**
 * Work parameters for {@link SchemaExportWorker}.
 *
 * @since 1.10.0
 */
interface SchemaExportParameters extends WorkParameters {

    /**
     * The target JPA specification version (e.g., {@code "2.2"} or {@code "3.1"}).
     *
     * @return The property tracking the JPA specification version.
     */
    Property<String> getJpaVersion()

    /**
     * The schema export action name ({@code "CREATE"}, {@code "DROP"}, or {@code "BOTH"}).
     *
     * @return The property tracking the schema export action name.
     */
    Property<String> getAction()

    /**
     * The list of fully-qualified entity class names to export DDL for.
     *
     * @return The list property tracking discovered entity class names.
     */
    ListProperty<String> getDiscoveredEntityClasses()

    /**
     * The list of external referenced entity class names discovered from {@code <jar-file>} dependencies.
     *
     * @return The list property tracking external referenced entity class names.
     * @since 1.11.0
     */
    ListProperty<String> getReferencedEntityClasses()

    /**
     * Vendor-specific exporter configuration settings.
     *
     * @return The map property tracking exporter settings.
     */
    MapProperty<String, Object> getSettings()

    /**
     * The target file where the generated DDL script will be written.
     *
     * @return The file property tracking the destination DDL script file.
     */
    RegularFileProperty getOutputFile()

}

/**
 * Gradle {@link WorkAction} that exports offline SQL DDL scripts via the
 * {@link SchemaExporter} SPI inside an isolated worker process or classloader.
 *
 * @since 1.10.0
 */
abstract class SchemaExportWorker implements WorkAction<SchemaExportParameters> {

    /** Logger instance for DDL export diagnostics. */
    private final Logger logger = Logging.getLogger(SchemaExportWorker)

    /**
     * Resolves the {@link persistence.tools.spi.SchemaExporterFactory} for the configured
     * JPA version and executes offline DDL generation to the target output file.
     */
    @Override
    void execute() {
        def jpaVersion = parameters.jpaVersion.get()
        def exportAction = SchemaExporter.Action.valueOf(parameters.action.get())
        def entityClasses = parameters.discoveredEntityClasses.get()
        def referencedClasses = parameters.referencedEntityClasses.getOrElse([])
        def providerSettings = parameters.settings.getOrElse([:])
        def destinationFile = parameters.outputFile.get().asFile

        destinationFile.parentFile?.mkdirs()

        SchemaExporter exporter
        try {
            SchemaExporterFactory factory = Helper.resolveExporterFactory(jpaVersion)
            exporter = factory.newSchemaExporter(entityClasses, referencedClasses, providerSettings)
        } catch (Exception e) {
            throw new GradleException("JPersist DDL Export failed during SchemaExporter initialization.", e)
        }

        try {
            logger.lifecycle("🗄️ Exporting offline JPA DDL script [action=${exportAction}] to: ${destinationFile.absolutePath}")
            exporter.export(exportAction, destinationFile)
            logger.lifecycle("✅ Offline DDL script successfully generated (${entityClasses.size()} entities).")
        } catch (Exception e) {
            throw new GradleException("JPersist DDL Export failed while writing DDL script to ${destinationFile.absolutePath}.", e)
        }
    }

    /**
     * Internal helper to resolve the appropriate {@link SchemaExporterFactory} SPI provider.
     */
    private static class Helper {

        /**
         * Resolves a {@link SchemaExporterFactory} matching the given JPA version.
         *
         * @param jpaVersion The JPA specification version string.
         * @return The resolved {@link SchemaExporterFactory} provider instance.
         */
        private static SchemaExporterFactory resolveExporterFactory(String jpaVersion) {
            return PersistenceServiceResolver.resolvePersistenceServiceProvider(jpaVersion, SchemaExporterFactory)
        }

    }

}
