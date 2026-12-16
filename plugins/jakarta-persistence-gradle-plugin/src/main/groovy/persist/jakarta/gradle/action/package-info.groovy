/**
 * Post-task actions for formatting generated persistence DDL and processing lint reports.
 * <p>
 * These actions run after their corresponding worker-backed Gradle tasks have
 * completed. DDL post-processing applies optional SQL formatting, while lint
 * actions convert the worker's JSON diagnostics to SARIF and check whether
 * reported errors should fail the build.
 * </p>
 * <ul>
 *     <li>{@link persist.jakarta.gradle.action.PersistenceDDLPostProcessAction} &mdash;
 *         Applies the configured SQL delimiter and header comment to a generated DDL script.</li>
 *     <li>{@link persist.jakarta.gradle.action.LintSarifReportAction} &mdash;
 *         Converts the deterministic JSON lint report to SARIF 2.1.0 when a SARIF output is configured.</li>
 *     <li>{@link persist.jakarta.gradle.action.LintFailureCheckAction} &mdash;
 *         Reads the JSON lint report and fails the build when it contains errors and
 *         {@code failOnError} is enabled.</li>
 * </ul>
 *
 * @since 1.12.0
 * @see persist.jakarta.gradle.task
 */
package persist.jakarta.gradle.action