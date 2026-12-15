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
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.workers.WorkAction
import org.gradle.workers.WorkerExecutor
import persist.jakarta.gradle.util.JPMSWorkerSupport
import persist.jakarta.gradle.worker.LintWorkParameters

import javax.inject.Inject

/**
 * Base cacheable Gradle task for static compile-time JPA linting tasks
 * ({@link LintEntityModel} and {@link LintNamedQueries}).
 * <p>
 * Centralizes common task inputs/outputs, worker isolation setup, and parameter
 * wiring into {@link LintWorkParameters}. Workers write filtered diagnostics to
 * JSON; plugin-attached actions can convert that report to SARIF and perform the
 * separate {@code failOnError} check after task execution.
 * </p>
 *
 * @since 1.12.0
 */
@CacheableTask
abstract class AbstractLintTask extends DefaultTask {

    /**
     * The active JPA specification version (e.g., {@code "2.2"} or {@code "3.1"}).
     *
     * @return The lazy property tracking the JPA specification version.
     */
    @Input
    abstract Property<String> getJpaVersion()

    /**
     * Whether the post-task failure check should fail the Gradle build when the
     * JSON diagnostic report contains errors.
     * <p>Defaults to {@code true}. When set to {@code false}, the post-task check logs the error
     * count as a warning instead of failing the build; diagnostic severities remain unchanged.</p>
     *
     * @return The lazy property tracking the build failure strategy on errors.
     */
    @Input
    abstract Property<Boolean> getFailOnError()

    /**
     * Whether sub-critical semantic validation warnings should be muted.
     * <p>Defaults to {@code false}.</p>
     *
     * @return The lazy property tracking the warning suppression strategy.
     */
    @Input
    abstract Property<Boolean> getIgnoreWarnings()

    /**
     * Optional allow-list of specific lint rule IDs to enforce. When empty, all rules are active.
     *
     * @return The lazy set property tracking included lint rule IDs.
     */
    @Optional
    @Input
    abstract SetProperty<String> getIncludedRules()

    /**
     * Optional set of rule IDs to suppress during linting.
     *
     * @return The lazy set property tracking excluded lint rule IDs.
     */
    @Optional
    @Input
    abstract SetProperty<String> getExcludedRules()

    /**
     * The list of discovered JPA entity class names to inspect.
     *
     * @return The lazy list property tracking discovered entity class names.
     */
    @Input
    abstract ListProperty<String> getDiscoveredEntityClasses()

    /**
     * Optional list of external JPA managed class names discovered from {@code jarFile}
     * dependencies so cross-module entity associations resolve cleanly during linting.
     *
     * @return The lazy list property tracking referenced external entity class names.
     * @since 1.12.0
     */
    @Optional
    @Input
    abstract ListProperty<String> getReferencedEntityClasses()

    /**
     * Vendor-specific settings forwarded to the SPI-loaded
     * {@link persistence.tools.spi.EntityModelLinterFactory} or
     * {@link persistence.tools.spi.NamedQueryLinterFactory}, according to the task type.
     *
     * @return The lazy map property tracking vendor-specific linter settings.
     */
    @Optional
    @Input
    abstract MapProperty<String, Object> getSettings()

    /**
     * Per-rule severity overrides keyed by rule identifier
     * ({@code ERROR}, {@code WARNING}, {@code INFO}, or {@code OFF}).
     *
     * @return The lazy map property tracking per-rule severity overrides.
     */
    @Optional
    @Input
    abstract MapProperty<String, String> getSeverityOverrides()

    /**
     * The input source directory holding the compiled Java class files.
     *
     * @return The lazy directory property tracking the compiled classes directory.
     */
    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract DirectoryProperty getClassesDir()

    /**
     * The runtime and compilation classpath containing the JPA provider binaries
     * and entity dependencies needed for reflection and bytecode analysis.
     *
     * @return The file collection managing the linter classpath.
     */
    @Classpath
    abstract ConfigurableFileCollection getClasspath()

    /**
     * The destination file where the structured JSON diagnostic report is written.
     *
     * @return The lazy file property tracking the JSON report destination.
     */
    @OutputFile
    abstract RegularFileProperty getLintReportFile()

    /**
     * Optional destination file where the SARIF 2.1.0 diagnostic report is written.
     *
     * @return The lazy file property tracking the SARIF report output location.
     */
    @Optional
    @OutputFile
    abstract RegularFileProperty getSarifReportFile()

    /**
     * The injected Gradle worker executor used to submit isolated linter work actions.
     *
     * @return The injected worker executor.
     */
    @Inject
    abstract WorkerExecutor getWorkerExecutor()

    /**
     * Submits the given {@link WorkAction} implementation to an isolated worker queue
     * (JPMS process isolation or standard classloader isolation) and awaits completion.
     *
     * @param workerClass The {@link WorkAction} class implementing the lint pass.
     * @param <W>         The worker action type accepting {@link LintWorkParameters}.
     */
    protected <W extends WorkAction<LintWorkParameters>> void executeLintWorker(Class<W> workerClass) {
        String version = getJpaVersion().get()
        String currentTaskName = getName()
        boolean suppressWarnings = getIgnoreWarnings().get()
        Set<String> activeRules = getIncludedRules().getOrElse([] as Set<String>)
        Set<String> suppressedRules = getExcludedRules().getOrElse([] as Set<String>)
        List<String> entities = getDiscoveredEntityClasses().getOrElse([])
        List<String> referencedEntities = getReferencedEntityClasses().getOrElse([])
        Map<String, Object> providerSettings = getSettings().getOrElse([:])
        Map<String, String> overriddenSeverities = getSeverityOverrides().getOrElse([:])
        File reportOutput = getLintReportFile().get().asFile

        def workQueue = JPMSWorkerSupport.createWorkQueue(
            getWorkerExecutor(),
            workerClass,
            version,
            getClassesDir().get().asFile,
            getClasspath().getFiles()
        )

        workQueue.submit(workerClass) { params ->
            params.taskName.set(currentTaskName)
            params.jpaVersion.set(version)
            params.ignoreWarnings.set(suppressWarnings)
            params.includedRules.set(activeRules)
            params.excludedRules.set(suppressedRules)
            params.discoveredEntityClasses.set(entities)
            params.referencedEntityClasses.set(referencedEntities)
            params.settings.set(providerSettings)
            params.severityOverrides.set(overriddenSeverities)
            params.lintReportFile.set(reportOutput)
        }

        workQueue.await()
    }

}
