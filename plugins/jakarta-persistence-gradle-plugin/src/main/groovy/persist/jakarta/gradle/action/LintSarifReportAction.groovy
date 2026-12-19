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

package persist.jakarta.gradle.action

import groovy.json.JsonSlurper
import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import persist.jakarta.gradle.util.ClassLineNumberResolver
import persist.jakarta.gradle.util.LintSarifSupport

/**
 * Post-task {@link Action} registered on lint tasks to transform the deterministic JSON
 * diagnostic report into a SARIF 2.1.0 report file.
 * <p>
 * Resolves physical source file URIs relative to the root project directory ({@code %SRCROOT%})
 * using the configured {@link #getSourceRoots sourceRoots} and {@link #getRootDirectory rootDirectory},
 * and records member-level {@code logicalLocations} when a non-entity subject name is present.
 * </p>
 *
 * @since 1.12.0
 */
abstract class LintSarifReportAction implements Action<Task> {

    /**
     * The logical SARIF driver name recorded under {@code runs[0].tool.driver.name}.
     *
     * @return The lazy property tracking the SARIF tool driver name.
     */
    @Input
    abstract Property<String> getToolName()

    /**
     * Optional root-project-relative source directory paths (e.g., {@code ["subproject/src/main/java"]})
     * used to resolve physical source URIs relative to {@code %SRCROOT%}.
     *
     * @return The lazy list property tracking root-relative source roots.
     */
    @Optional
    @Input
    abstract ListProperty<String> getSourceRoots()

    /**
     * Optional root project directory used to disambiguate which source root contains a given source file.
     *
     * @return The lazy directory property tracking the root project directory.
     */
    @Optional
    @Internal
    abstract DirectoryProperty getRootDirectory()

    /**
     * The compiled classes directory scanned for bytecode debug line-number metadata.
     *
     * @return The lazy directory property tracking the compiled classes directory.
     */
    @Optional
    @InputDirectory
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract DirectoryProperty getClassesDir()

    /**
     * The input JSON diagnostic report file produced by the lint worker.
     *
     * @return The lazy file property tracking the input JSON report.
     */
    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract RegularFileProperty getLintReportFile()

    /**
     * Optional destination file where the SARIF 2.1.0 diagnostic report is written.
     *
     * @return The lazy file property tracking the output SARIF report.
     */
    @Optional
    @OutputFile
    abstract RegularFileProperty getSarifReportFile()

    @Override
    void execute(Task task) {
        File sarifFile = getSarifReportFile().getOrNull()?.asFile
        File jsonFile = getLintReportFile().get().asFile
        if (sarifFile == null || !jsonFile.exists()) {
            return
        }

        Map<String, Object> report = (Map<String, Object>) new JsonSlurper().parse(jsonFile)
        List<Map<String, Object>> diagnostics = (List<Map<String, Object>>) (report.diagnostics ?: [])
        Map<String, ClassLineNumberResolver.ClassLineInfo> bytecodeLines =
            ClassLineNumberResolver.scanClassesDir(getClassesDir().getOrNull()?.asFile)
        LintSarifSupport.writeSarifReport(
            sarifFile,
            getToolName().get(),
            diagnostics,
            getSourceRoots().getOrElse([]),
            getRootDirectory().getOrNull()?.asFile,
            bytecodeLines
        )
    }

}
