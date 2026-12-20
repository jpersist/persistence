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

import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Cacheable Gradle task that aggregates outputs from {@link LintEntityModel},
 * {@link LintNamedQueries}, {@link ValidatePersistenceSchema}, and {@link GeneratePersistenceDDL}
 * into a consolidated, self-contained HTML dashboard ({@code index.html}) and a
 * GitHub Actions step-summary-ready Markdown report ({@code summary.md}).
 *
 * @since 1.13.0
 */
@CacheableTask
abstract class GeneratePersistenceReport extends DefaultTask {

    /**
     * The logical project name displayed in report headers.
     *
     * @return The lazy property tracking the project display name.
     */
    @Input
    abstract Property<String> getProjectName()

    /**
     * The Java source set name (e.g., {@code "main"}).
     *
     * @return The lazy property tracking the source set name.
     */
    @Input
    abstract Property<String> getSourceSetName()

    /**
     * The active JPA specification version string (e.g., {@code "3.1"}).
     *
     * @return The lazy property tracking the JPA specification version.
     */
    @Input
    abstract Property<String> getJpaVersion()

    /**
     * Sorted list of discovered JPA managed class names in this source set.
     *
     * @return The lazy list property tracking discovered entity class names.
     */
    @Input
    abstract ListProperty<String> getDiscoveredEntityClasses()

    /**
     * Optional relative subdirectory configured on {@code persistence.<sourceSet>.ddl.baseDir}
     * (e.g., {@code "schema"}), used to reconstruct relative DDL script paths when present.
     *
     * @return The lazy property tracking the optional DDL relative subdirectory.
     */
    @Optional
    @Input
    abstract Property<String> getDdlBaseDir()

    /**
     * Collection of optional JSON diagnostic and validation report files
     * ({@code lintEntityModel-report.json}, {@code lintNamedQueries-report.json},
     * and {@code validatePersistenceSchema-report.json}) to aggregate.
     *
     * @return The configurable file collection tracking JSON report inputs.
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract ConfigurableFileCollection getReportFiles()

    /**
     * File tree or collection of generated offline SQL DDL scripts to summarize.
     *
     * @return The configurable file collection tracking generated SQL DDL files.
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract ConfigurableFileCollection getDdlFiles()

    /**
     * Optional destination file for the consolidated HTML summary report ({@code index.html}).
     *
     * @return The lazy file property tracking the HTML report output.
     */
    @Optional
    @OutputFile
    abstract RegularFileProperty getHtmlReportFile()

    /**
     * Optional destination file for the consolidated Markdown summary report ({@code summary.md}).
     *
     * @return The lazy file property tracking the Markdown report output.
     */
    @Optional
    @OutputFile
    abstract RegularFileProperty getMarkdownReportFile()

    /**
     * Aggregates available diagnostic and generation outputs and writes the configured
     * HTML and/or Markdown summary reports.
     */
    @TaskAction
    void generateReport() {
        Set<File> reports = getReportFiles().files
        File entityLintFile = reports.find { it.name.endsWith('entity-model-report.json') }
        File queryLintFile = reports.find { it.name.endsWith('named-queries-report.json') }
        File validationFile = reports.find { it.name.endsWith('persistence-schema-report.json') }

        ReportModel model = Helper.collectModel(
            getProjectName().get(),
            getSourceSetName().get(),
            getJpaVersion().get(),
            getDiscoveredEntityClasses().getOrElse([]),
            entityLintFile,
            queryLintFile,
            validationFile,
            getDdlFiles().files,
            getDdlBaseDir().orNull
        )

        File htmlFile = getHtmlReportFile().getOrNull()?.asFile
        if (htmlFile != null) {
            htmlFile.parentFile?.mkdirs()
            htmlFile.setText(Helper.renderHtml(model), 'UTF-8')
            logger.lifecycle("📄 Generated consolidated HTML persistence report: ${htmlFile.absolutePath}")
        }

        File mdFile = getMarkdownReportFile().getOrNull()?.asFile
        if (mdFile != null) {
            mdFile.parentFile?.mkdirs()
            mdFile.setText(Helper.renderMarkdown(model), 'UTF-8')
            logger.lifecycle("📝 Generated consolidated Markdown persistence report: ${mdFile.absolutePath}")
        }
    }

    /**
     * Immutable aggregated report model.
     */
    private static final class ReportModel {
        String projectName
        String sourceSetName
        String jpaVersion
        List<String> discoveredEntities
        Map<String, Object> entityLintReport
        Map<String, Object> queryLintReport
        Map<String, Object> validationReport
        List<Map<String, Object>> ddlScripts
        int totalErrors
        int totalWarnings
        int totalInfos
    }

    /**
     * Static rendering and aggregation helper isolated from Gradle task decoration.
     */
    private static final class Helper {

        static ReportModel collectModel(String projectName,
                                        String sourceSetName,
                                        String jpaVersion,
                                        List<String> entities,
                                        File entityLintFile,
                                        File queryLintFile,
                                        File validationFile,
                                        Set<File> ddlFileSet,
                                        String ddlBaseDir) {
            JsonSlurper slurper = new JsonSlurper()
            Map<String, Object> entityLint = parseJsonIfExists(slurper, entityLintFile)
            Map<String, Object> queryLint = parseJsonIfExists(slurper, queryLintFile)
            Map<String, Object> validation = parseJsonIfExists(slurper, validationFile)
            List<Map<String, Object>> ddlScripts = collectDdlScripts(ddlFileSet, ddlBaseDir)

            int errors = ((entityLint?.errorCount ?: 0) as int) + ((queryLint?.errorCount ?: 0) as int)
            int warnings = ((entityLint?.warningCount ?: 0) as int) + ((queryLint?.warningCount ?: 0) as int)
            int infos = ((entityLint?.infoCount ?: 0) as int) + ((queryLint?.infoCount ?: 0) as int)

            if (validation != null && validation.status?.toString()?.equalsIgnoreCase('FAILED')) {
                errors += 1
            }

            return new ReportModel(
                projectName: projectName,
                sourceSetName: sourceSetName,
                jpaVersion: jpaVersion,
                discoveredEntities: entities,
                entityLintReport: entityLint,
                queryLintReport: queryLint,
                validationReport: validation,
                ddlScripts: ddlScripts,
                totalErrors: errors,
                totalWarnings: warnings,
                totalInfos: infos
            )
        }

        private static List<Map<String, Object>> collectDdlScripts(Set<File> ddlFileSet, String ddlBaseDir) {
            List<Map<String, Object>> scripts = []
            if (ddlFileSet == null || ddlFileSet.isEmpty()) {
                return scripts
            }
            String normalizedBaseDir = ddlBaseDir?.trim()
            if (normalizedBaseDir) {
                normalizedBaseDir = normalizedBaseDir.replace('\\', '/').replaceAll('^/+|/+$', '')
            }

            List<File> sqlFiles = ddlFileSet.findAll { File f -> f.isFile() && f.name.endsWith('.sql') }.toList()
            sqlFiles.sort { File a, File b -> a.absolutePath <=> b.absolutePath }

            sqlFiles.each { File f ->
                File parent = f.parentFile
                String dialect
                String relPath
                if (normalizedBaseDir && parent != null) {
                    String parentForward = parent.absolutePath.replace('\\', '/')
                    if (parentForward.endsWith("/${normalizedBaseDir}")) {
                        String prefix = parentForward.substring(0, parentForward.length() - normalizedBaseDir.length() - 1)
                        int lastSlash = prefix.lastIndexOf('/')
                        dialect = lastSlash >= 0 ? prefix.substring(lastSlash + 1) : 'default'
                        relPath = "${dialect}/${normalizedBaseDir}/${f.name}"
                    } else {
                        dialect = parent.name ?: 'default'
                        relPath = "${dialect}/${f.name}"
                    }
                } else {
                    dialect = parent?.name ?: 'default'
                    relPath = "${dialect}/${f.name}"
                }

                int lineCount = f.readLines('UTF-8').size()
                scripts.add([
                    dialect     : dialect,
                    relativePath: relPath,
                    sizeBytes   : f.length(),
                    lineCount   : lineCount
                ])
            }
            return scripts
        }

        private static Map<String, Object> parseJsonIfExists(JsonSlurper slurper, File file) {
            if (file != null && file.isFile()) {
                return (Map<String, Object>) slurper.parse(file)
            }
            return null
        }

        static String renderMarkdown(ReportModel m) {
            StringBuilder sb = new StringBuilder()
            String overallBadge = m.totalErrors > 0 ? '❌ FAILED' : (m.totalWarnings > 0 ? '⚠️ PASSED WITH WARNINGS' : '✅ PASSED')

            sb.append("## JPersist Summary — `${m.projectName}` (`${m.sourceSetName}`)\n\n")
            sb.append("* **Status:** ${overallBadge}\n")
            sb.append("* **JPA Specification:** `${m.jpaVersion}`\n")
            sb.append("* **Discovered Managed Entities:** `${m.discoveredEntities.size()}`\n")
            sb.append("* **Diagnostics:** `${m.totalErrors}` error(s), `${m.totalWarnings}` warning(s), `${m.totalInfos}` info\n")
            sb.append("* **Generated DDL Scripts:** `${m.ddlScripts.size()}`\n\n")

            appendLintMarkdownSection(sb, 'Entity Model Linter (`lintEntityModel`)', m.entityLintReport)
            appendLintMarkdownSection(sb, 'Named Query Linter (`lintNamedQueries`)', m.queryLintReport)

            if (m.validationReport != null) {
                sb.append("### Schema Validation (`validatePersistenceSchema`)\n\n")
                sb.append("| Status | Processed Entities | Persistence Units |\n")
                sb.append("| :--- | :---: | :--- |\n")
                String units = (m.validationReport.persistenceUnits ?: m.validationReport.units ?: '—').toString()
                sb.append("| `${m.validationReport.status ?: 'UNKNOWN'}` | `${m.validationReport.processedEntities ?: 0}` | `${escapeMd(units)}` |\n\n")
            }

            if (!m.ddlScripts.isEmpty()) {
                sb.append("### Generated Offline SQL DDL Scripts (`generatePersistenceDDL`)\n\n")
                sb.append("| Dialect | Script Path | Lines | Size (Bytes) |\n")
                sb.append("| :--- | :--- | :---: | :---: |\n")
                m.ddlScripts.each { Map<String, Object> s ->
                    sb.append("| `${escapeMd(s.dialect.toString())}` | `${escapeMd(s.relativePath.toString())}` | ${s.lineCount} | ${s.sizeBytes} |\n")
                }
                sb.append('\n')
            }

            return sb.toString()
        }

        private static void appendLintMarkdownSection(StringBuilder sb, String title, Map<String, Object> report) {
            if (report == null) {
                return
            }
            sb.append("### ${title}\n\n")
            List<Map<String, Object>> diags = (List<Map<String, Object>>) (report.diagnostics ?: [])
            if (diags.isEmpty()) {
                sb.append("No diagnostics reported (`${report.inspectedClasses ?: 0}` class(es) inspected).\n\n")
                return
            }
            sb.append("| Severity | Rule | Location | Message |\n")
            sb.append("| :--- | :--- | :--- | :--- |\n")
            diags.each { Map<String, Object> d ->
                String cls = (d.className ?: '').toString()
                String sub = (d.subjectName ?: '').toString()
                String loc = (sub && d.subjectType != 'ENTITY') ? "${cls}#${sub}" : cls
                sb.append("| `${escapeMd((d.severity ?: '').toString())}` | `${escapeMd((d.ruleId ?: '').toString())}` | `${escapeMd(loc)}` | ${escapeMd((d.message ?: '').toString())} |\n")
            }
            sb.append('\n')
        }

        static String renderHtml(ReportModel m) {
            String statusClass = m.totalErrors > 0 ? 'badge-error' : (m.totalWarnings > 0 ? 'badge-warn' : 'badge-ok')
            String statusText = m.totalErrors > 0 ? 'FAILED' : (m.totalWarnings > 0 ? 'PASSED WITH WARNINGS' : 'PASSED')

            StringBuilder sb = new StringBuilder()
            sb.append('<!DOCTYPE html>\n<html lang="en">\n<head>\n  <meta charset="UTF-8">\n')
            sb.append("  <title>JPersist Summary — ${escapeHtml(m.projectName)} (${escapeHtml(m.sourceSetName)})</title>\n")
            sb.append('  <style>\n')
            sb.append('    :root { --bg: #f8fafc; --card: #ffffff; --text: #0f172a; --muted: #64748b; --border: #e2e8f0; }\n')
            sb.append('    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: var(--bg); color: var(--text); margin: 0; padding: 2rem; line-height: 1.5; }\n')
            sb.append('    .container { max-width: 1120px; margin: 0 auto; }\n')
            sb.append('    header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 1.5rem; }\n')
            sb.append('    h1 { font-size: 1.5rem; margin: 0; }\n')
            sb.append('    .subtitle { color: var(--muted); font-size: 0.9rem; margin-top: 0.25rem; }\n')
            sb.append('    .badge { padding: 0.35rem 0.75rem; border-radius: 999px; font-weight: 600; font-size: 0.8rem; }\n')
            sb.append('    .badge-ok { background: #dcfce7; color: #166534; }\n')
            sb.append('    .badge-warn { background: #fef3c7; color: #92400e; }\n')
            sb.append('    .badge-error { background: #fee2e2; color: #991b1b; }\n')
            sb.append('    .badge-info { background: #dbeafe; color: #1e40af; }\n')
            sb.append('    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 1rem; margin-bottom: 2rem; }\n')
            sb.append('    .kpi { background: var(--card); border: 1px solid var(--border); border-radius: 0.5rem; padding: 1rem; }\n')
            sb.append('    .kpi-label { color: var(--muted); font-size: 0.75rem; text-transform: uppercase; letter-spacing: 0.05em; }\n')
            sb.append('    .kpi-value { font-size: 1.6rem; font-weight: 700; margin-top: 0.25rem; }\n')
            sb.append('    section { background: var(--card); border: 1px solid var(--border); border-radius: 0.5rem; padding: 1.25rem; margin-bottom: 1.5rem; }\n')
            sb.append('    h2 { font-size: 1.1rem; margin: 0 0 1rem 0; }\n')
            sb.append('    table { width: 100%; border-collapse: collapse; font-size: 0.875rem; }\n')
            sb.append('    th, td { text-align: left; padding: 0.6rem 0.75rem; border-bottom: 1px solid var(--border); vertical-align: top; }\n')
            sb.append('    th { background: #f1f5f9; font-weight: 600; }\n')
            sb.append('    code { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 0.82rem; }\n')
            sb.append('    .empty { color: var(--muted); font-style: italic; }\n')
            sb.append('  </style>\n</head>\n<body>\n<div class="container">\n')
            sb.append("  <header><div><h1>JPersist Persistence Summary</h1><div class=\"subtitle\">Project: <strong>${escapeHtml(m.projectName)}</strong> &middot; Source Set: <code>${escapeHtml(m.sourceSetName)}</code> &middot; JPA <code>${escapeHtml(m.jpaVersion)}</code></div></div><span class=\"badge ${statusClass}\">${statusText}</span></header>\n")
            sb.append("  <div class=\"grid\"><div class=\"kpi\"><div class=\"kpi-label\">Managed Entities</div><div class=\"kpi-value\">${m.discoveredEntities.size()}</div></div><div class=\"kpi\"><div class=\"kpi-label\">Errors</div><div class=\"kpi-value\">${m.totalErrors}</div></div><div class=\"kpi\"><div class=\"kpi-label\">Warnings</div><div class=\"kpi-value\">${m.totalWarnings}</div></div><div class=\"kpi\"><div class=\"kpi-label\">Info</div><div class=\"kpi-value\">${m.totalInfos}</div></div><div class=\"kpi\"><div class=\"kpi-label\">DDL Scripts</div><div class=\"kpi-value\">${m.ddlScripts.size()}</div></div></div>\n")

            appendLintHtmlSection(sb, 'Entity Model Linter (lintEntityModel)', m.entityLintReport)
            appendLintHtmlSection(sb, 'Named Query Linter (lintNamedQueries)', m.queryLintReport)

            if (m.validationReport != null) {
                String units = (m.validationReport.persistenceUnits ?: m.validationReport.units ?: '—').toString()
                sb.append('  <section><h2>Schema Validation (validatePersistenceSchema)</h2><table><thead><tr><th>Status</th><th>Processed Entities</th><th>Details</th></tr></thead><tbody>')
                sb.append("<tr><td><code>${escapeHtml((m.validationReport.status ?: 'UNKNOWN').toString())}</code></td><td>${m.validationReport.processedEntities ?: 0}</td><td><code>${escapeHtml(units)}</code></td></tr>")
                sb.append('</tbody></table></section>\n')
            }

            if (!m.ddlScripts.isEmpty()) {
                sb.append('  <section><h2>Generated Offline SQL DDL Scripts (generatePersistenceDDL)</h2><table><thead><tr><th>Dialect</th><th>Script Path</th><th>Lines</th><th>Size (Bytes)</th></tr></thead><tbody>\n')
                m.ddlScripts.each { Map<String, Object> s ->
                    sb.append("    <tr><td><code>${escapeHtml(s.dialect.toString())}</code></td><td><code>${escapeHtml(s.relativePath.toString())}</code></td><td>${s.lineCount}</td><td>${s.sizeBytes}</td></tr>\n")
                }
                sb.append('  </tbody></table></section>\n')
            }

            sb.append("  <section><h2>Discovered Managed Classes (${m.discoveredEntities.size()})</h2>")
            if (m.discoveredEntities.isEmpty()) {
                sb.append('<p class="empty">No JPA managed classes discovered in this source set.</p>')
            } else {
                sb.append('<ul>\n')
                m.discoveredEntities.each { String cls ->
                    sb.append("    <li><code>${escapeHtml(cls)}</code></li>\n")
                }
                sb.append('  </ul>')
            }
            sb.append('</section>\n</div>\n</body>\n</html>\n')
            return sb.toString()
        }

        private static void appendLintHtmlSection(StringBuilder sb, String title, Map<String, Object> report) {
            if (report == null) {
                return
            }
            sb.append("  <section><h2>${escapeHtml(title)}</h2>")
            List<Map<String, Object>> diags = (List<Map<String, Object>>) (report.diagnostics ?: [])
            if (diags.isEmpty()) {
                sb.append("<p class=\"empty\">No diagnostics reported (${report.inspectedClasses ?: 0} class(es) inspected).</p></section>\n")
                return
            }
            sb.append('<table><thead><tr><th>Severity</th><th>Rule</th><th>Location</th><th>Message</th></tr></thead><tbody>\n')
            diags.each { Map<String, Object> d ->
                String sev = (d.severity ?: 'WARNING').toString()
                String badgeCls = sev == 'ERROR' ? 'badge-error' : (sev == 'INFO' ? 'badge-info' : 'badge-warn')
                String cls = (d.className ?: '').toString()
                String sub = (d.subjectName ?: '').toString()
                String loc = (sub && d.subjectType != 'ENTITY') ? "${cls}#${sub}" : cls
                sb.append("    <tr><td><span class=\"badge ${badgeCls}\">${escapeHtml(sev)}</span></td><td><code>${escapeHtml((d.ruleId ?: '').toString())}</code></td><td><code>${escapeHtml(loc)}</code></td><td>${escapeHtml((d.message ?: '').toString())}</td></tr>\n")
            }
            sb.append('  </tbody></table></section>\n')
        }

        private static String escapeHtml(String value) {
            return value
                .replace('&', '&amp;')
                .replace('<', '&lt;')
                .replace('>', '&gt;')
                .replace('"', '&quot;')
        }

        private static String escapeMd(String value) {
            return value
                .replace('|', '\\|')
                .replace('\r', ' ')
                .replace('\n', ' ')
        }

    }

}
