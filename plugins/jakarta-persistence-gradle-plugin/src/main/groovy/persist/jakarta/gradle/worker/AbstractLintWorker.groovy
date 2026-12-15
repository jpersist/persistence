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

import groovy.json.JsonOutput
import org.gradle.api.GradleException
import org.gradle.api.logging.Logger
import org.gradle.api.logging.Logging
import org.gradle.workers.WorkAction
import persist.jakarta.gradle.util.LintSarifSupport

import persistence.tools.LintDiagnostic
import persistence.tools.LintSeverity

/**
 * Base Gradle {@link WorkAction} for static compile-time JPA linters
 * ({@link EntityModelLintWorker} and {@link LintNamedQueriesWorker}).
 * <p>
 * Extracts common {@link LintWorkParameters}, merges discovered and external
 * {@code jarFile} referenced entity classes, normalizes provider settings and
 * per-rule {@link LintSeverity} overrides, delegates lint execution to subclasses,
 * and emits the deterministic JSON diagnostic report.
 * </p>
 *
 * @since 1.12.0
 */
abstract class AbstractLintWorker implements WorkAction<LintWorkParameters> {

    private final Logger logger = Logging.getLogger(getClass())

    @Override
    void execute() {
        String taskName = parameters.taskName.get()
        String jpaVersion = parameters.jpaVersion.get()
        boolean ignoreWarnings = parameters.ignoreWarnings.get()
        Set<String> includedRules = parameters.includedRules.getOrElse([] as Set<String>)
            .collect { it.trim().toUpperCase(Locale.ROOT) } as Set<String>
        Set<String> excludedRules = parameters.excludedRules.getOrElse([] as Set<String>)
            .collect { it.trim().toUpperCase(Locale.ROOT) } as Set<String>
        List<String> entityClasses = parameters.discoveredEntityClasses.get()
        List<String> referencedClasses = parameters.referencedEntityClasses.getOrElse([])
        Map<String, Object> rawSettings = parameters.settings.getOrElse([:])
        Map<String, String> overriddenSeverities = parameters.severityOverrides.getOrElse([:])
        File reportFile = parameters.lintReportFile.get().asFile

        List<String> allDiscoveredClasses = List.copyOf(new LinkedHashSet<>(entityClasses + referencedClasses))

        Map<String, String> stringSettings = new LinkedHashMap<>()
        rawSettings.each { String k, Object v ->
            if (v != null) {
                stringSettings.put(k, v.toString())
            }
        }

        Map<String, LintSeverity> severityMap = new LinkedHashMap<>()
        overriddenSeverities.each { String ruleId, String level ->
            if (ruleId != null && !ruleId.trim().isEmpty() && level != null && !level.trim().isEmpty()) {
                String canonical = LintSarifSupport.normalizeSeverity(level)
                severityMap.put(ruleId.trim().toUpperCase(Locale.ROOT), LintSeverity.valueOf(canonical))
            }
        }

        logger.lifecycle(getStartMessage(entityClasses.size()))

        try {
            List<LintDiagnostic> allDiagnostics = lintEntities(jpaVersion, allDiscoveredClasses, stringSettings, severityMap)

            reportDiagnostics(
                taskName,
                ignoreWarnings,
                includedRules,
                excludedRules,
                entityClasses,
                allDiagnostics,
                reportFile
            )
        } catch (Exception e) {
            throw new GradleException(getFailureMessage(), e)
        }
    }

    /**
     * Instantiates and executes the target {@link persistence.tools.PersistenceLinter}
     * SPI implementation for the given JPA version, merged entity classes, provider
     * settings, and per-rule severity overrides.
     *
     * @param jpaVersion        The active JPA specification version string.
     * @param entityClasses     The combined list of owned and external referenced JPA entity class names.
     * @param settings          The normalized string settings map for the linter provider.
     * @param severityOverrides Per-rule {@link LintSeverity} overrides keyed by uppercase rule ID.
     * @return The list of raw {@link LintDiagnostic} findings produced by the linter.
     */
    protected abstract List<LintDiagnostic> lintEntities(String jpaVersion,
                                                         List<String> entityClasses,
                                                         Map<String, String> settings,
                                                         Map<String, LintSeverity> severityOverrides)
    /**
     * Returns the lifecycle progress message logged before running the linter pass.
     *
     * @param entityCount The number of discovered entity classes being audited.
     * @return The formatted progress message.
     */
    protected abstract String getStartMessage(int entityCount)

    /**
     * Returns the error message wrapped in {@link GradleException} if linter initialization
     * or execution throws an unexpected exception.
     *
     * @return The formatted failure message.
     */
    protected abstract String getFailureMessage()

    /**
     * Filters raw {@link LintDiagnostic} findings against active rule allow/deny lists,
     * {@link LintSeverity#OFF} overrides, and warning suppression flags, logs each
     * retained diagnostic, and writes the deterministic JSON report file.
     *
     * @param taskName         The name of the executing Gradle task.
     * @param ignoreWarnings   Whether {@link LintSeverity#WARNING} findings should be omitted.
     * @param includedRules    Normalized uppercase rule IDs to include (empty means all active).
     * @param excludedRules    Normalized uppercase rule IDs to exclude.
     * @param entityClassNames The owned JPA entity class names counted under {@code inspectedClasses}.
     * @param allDiagnostics   The unfiltered list of diagnostics returned by the linter.
     * @param reportFile       The destination JSON report file.
     */
    private void reportDiagnostics(String taskName,
                                  boolean ignoreWarnings,
                                  Set<String> includedRules,
                                  Set<String> excludedRules,
                                  List<String> entityClassNames,
                                  List<LintDiagnostic> allDiagnostics,
                                  File reportFile) {
        def log = logger

        List<Map<String, Object>> diagnostics = []

        // Apply rule allow-list / ignore-list / OFF / ignoreWarnings filters
        List<LintDiagnostic> filteredDiagnostics = allDiagnostics.findAll { LintDiagnostic d ->
            if (d.severity() == LintSeverity.OFF) {
                return false
            }
            String normalizedRule = d.ruleId()?.trim()?.toUpperCase(Locale.ROOT)
            if (!includedRules.isEmpty() && !includedRules.contains(normalizedRule)) {
                return false
            }
            if (excludedRules.contains(normalizedRule)) {
                return false
            }
            if (ignoreWarnings && d.severity() == LintSeverity.WARNING) {
                return false
            }
            return true
        }

        int errorCount = 0
        int warningCount = 0
        int infoCount = 0

        filteredDiagnostics.each { LintDiagnostic d ->
            String subjectName = d.subjectName()
            String subjectType = d.subjectType()?.name()
            String location = subjectName ? "${d.className()}#${subjectName}" : d.className()
            String effectiveSeverity = d.severity().name()

            diagnostics.add([
                severity   : effectiveSeverity,
                ruleId     : d.ruleId(),
                className  : d.className(),
                subjectType: subjectType,
                subjectName: subjectName,
                message    : d.message()
            ])
            switch (d.severity()) {
                case LintSeverity.ERROR:
                    errorCount++
                    log.error("   ❌ [${d.ruleId()}] ${location}: ${d.message()}")
                    break
                case LintSeverity.WARNING:
                    warningCount++
                    log.warn("   ⚠️ [${d.ruleId()}] ${location}: ${d.message()}")
                    break
                case LintSeverity.INFO:
                    infoCount++
                    log.info("   ℹ️ [${d.ruleId()}] ${location}: ${d.message()}")
                    break
            }
        }

        Map<String, Object> reportPayload = [
            taskName        : taskName,
            inspectedClasses: entityClassNames.size(),
            errorCount      : errorCount,
            warningCount    : warningCount,
            infoCount       : infoCount,
            diagnostics     : diagnostics
        ]
        reportFile.parentFile?.mkdirs()
        reportFile.setText(JsonOutput.prettyPrint(JsonOutput.toJson(reportPayload)), 'UTF-8')
    }

}
