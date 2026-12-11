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

package persist.jakarta.gradle.task

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.workers.WorkerExecutor
import persist.jakarta.gradle.plugin.JakartaPersistencePlugin
import persist.jakarta.gradle.util.JPMSWorkerSupport
import persist.jakarta.gradle.worker.SchemaExportParameters
import persist.jakarta.gradle.worker.SchemaExportWorker
import persistence.tools.SchemaExporter

import javax.inject.Inject

/**
 * Cacheable Gradle task that exports offline SQL DDL scripts ({@code CREATE}, {@code DROP},
 * or {@code BOTH}) from compiled JPA entities without requiring a live database connection.
 *
 * @since 1.10.0
 */
@CacheableTask
abstract class GeneratePersistenceDDL extends DefaultTask {

    /**
     * The active JPA specification version (e.g., {@code "2.2"} or {@code "3.1"}).
     *
     * @return The lazy property tracking the JPA specification version.
     */
    @Input
    abstract Property<String> getJpaVersion()

    /**
     * The schema export action ({@code CREATE}, {@code DROP}, or {@code BOTH}).
     *
     * @return The lazy property tracking the schema export action.
     */
    @Input
    abstract Property<SchemaExporter.Action> getAction()

    /**
     * The list of discovered JPA entity class names to include in DDL script generation.
     *
     * @return The lazy list property tracking discovered entity class names.
     */
    @Input
    abstract ListProperty<String> getDiscoveredEntityClasses()

    /**
     * Vendor-specific exporter settings (e.g., {@code hibernate.dialect}).
     *
     * @return The lazy map property tracking vendor-specific exporter settings.
     */
    @Optional
    @Input
    abstract MapProperty<String, Object> getSettings()

    /**
     * The compiled classes directory containing the entity bytecode.
     *
     * @return The lazy directory property tracking the compiled classes directory.
     */
    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract DirectoryProperty getClassesDir()

    /**
     * The runtime and compilation classpath used to resolve entity mappings and provider classes.
     *
     * @return The configurable file collection managing the classpath.
     */
    @Classpath
    abstract ConfigurableFileCollection getClasspath()

    /**
     * External {@code <jar-file>} archives whose JPA managed classes must be loaded
     * into the persistence metamodel to resolve foreign keys without emitting DDL
     * statements for their tables.
     *
     * @return The configurable file collection tracking external {@code <jar-file>} archives.
     * @since 1.11.0
     */
    @Classpath
    abstract ConfigurableFileCollection getJarFiles()

    /**
     * The destination file where the generated SQL DDL script is written.
     *
     * @return The lazy file property tracking the destination DDL script file.
     */
    @OutputFile
    abstract RegularFileProperty getOutputFile()

    /**
     * The injected Gradle worker executor used to dispatch isolated DDL export work.
     *
     * @return The injected worker executor.
     */
    @Inject
    abstract WorkerExecutor getWorkerExecutor()

    /**
     * Executes the offline SQL DDL generation task by submitting a {@link SchemaExportWorker}
     * to an isolated worker queue configured for JPMS or standard classloader isolation.
     */
    @TaskAction
    void generateDDL() {
        def version = getJpaVersion().get()
        def actionName = getAction().get().name()
        def entities = getDiscoveredEntityClasses().getOrElse([])
        def referencedEntities = discoverReferencedEntities(getJarFiles().getFiles(), version)
        def settingsMap = getSettings().getOrElse([:])
        def file = getOutputFile().get().asFile

        def workQueue = JPMSWorkerSupport.createWorkQueue(
            getWorkerExecutor(),
            SchemaExportWorker,
            version,
            getClassesDir().get().asFile,
            getClasspath().getFiles()
        )

        workQueue.submit(SchemaExportWorker) { SchemaExportParameters params ->
            params.jpaVersion.set(version)
            params.action.set(actionName)
            params.discoveredEntityClasses.set(entities)
            params.referencedEntityClasses.set(referencedEntities)
            params.settings.set(settingsMap)
            params.outputFile.set(file)
        }

        // Ensure that `doLast` actions are executed after output file generation
        workQueue.await()
    }

    private static List<String> discoverReferencedEntities(Set<File> jarFiles, String jpaVersion) {
        def namespacePrefix = JakartaPersistencePlugin.isLegacyJpaVersion(jpaVersion) ? 'javax' : 'jakarta'
        return JakartaPersistencePlugin.discoverJpaClassesFromJars(jarFiles, namespacePrefix)
    }
}
