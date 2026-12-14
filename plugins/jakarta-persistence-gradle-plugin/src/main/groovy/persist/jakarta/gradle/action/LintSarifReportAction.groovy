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
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import persist.jakarta.gradle.util.LintSarifSupport

/**
 * Post-task {@link Action} registered on lint tasks to transform the deterministic JSON
 * diagnostic report into a SARIF 2.1.0 report file.
 *
 * @since 1.12.0
 */
abstract class LintSarifReportAction implements Action<Task> {

    @Input
    abstract Property<String> getToolName()

    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract RegularFileProperty getLintReportFile()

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
        LintSarifSupport.writeSarifReport(sarifFile, getToolName().get(), diagnostics)
    }

}
