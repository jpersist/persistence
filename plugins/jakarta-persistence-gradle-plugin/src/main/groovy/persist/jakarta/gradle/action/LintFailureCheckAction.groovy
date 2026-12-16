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
import org.gradle.api.GradleException
import org.gradle.api.Task
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity

/**
 * Post-task {@link Action} registered on lint tasks to inspect the generated JSON
 * diagnostic report and fail the build when {@code errorCount > 0} and {@code failOnError}
 * is {@code true}. When disabled, it logs an error-count warning without changing the
 * diagnostic severities. It runs after the optional SARIF report action.
 *
 * @since 1.12.0
 */
abstract class LintFailureCheckAction implements Action<Task> {

    /**
     * Human-readable linter label used in build failure and completion log messages
     * (e.g., {@code "JPersist Entity Model Linter"}).
     *
     * @return The lazy property tracking the linter display label.
     */
    @Input
    abstract Property<String> getLinterLabel()

    /**
     * Controls whether detecting one or more errors ({@code errorCount > 0}) fails
     * the Gradle task with a {@link GradleException} or logs a warning instead.
     *
     * @return The lazy property tracking the build failure strategy on lint errors.
     */
    @Input
    abstract Property<Boolean> getFailOnError()

    /**
     * The input JSON diagnostic report file produced by the lint worker.
     *
     * @return The lazy file property tracking the input JSON report.
     */
    @InputFile
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract RegularFileProperty getLintReportFile()

    @Override
    void execute(Task task) {
        File jsonFile = getLintReportFile().get().asFile
        if (!jsonFile.exists()) {
            return
        }

        Map<String, Object> report = (Map<String, Object>) new JsonSlurper().parse(jsonFile)
        int errorCount = (report.errorCount ?: 0) as int
        int warningCount = (report.warningCount ?: 0) as int
        int inspectedClasses = (report.inspectedClasses ?: 0) as int

        String label = getLinterLabel().get()
        boolean failOnErr = getFailOnError().get()

        if (errorCount > 0) {
            String summary = "${label} detected ${errorCount} error(s) and ${warningCount} warning(s)."
            if (failOnErr) {
                throw new GradleException(summary)
            }
            task.logger.warn("⚠️ ${summary} (failOnError=false)")
        } else {
            task.logger.lifecycle("✅ ${label} completed cleanly (${inspectedClasses} classes inspected, ${warningCount} warning(s)).")
        }
    }

}
