/**
 * Gradle Worker API implementations for Jakarta Persistence build-time analysis.
 * <p>
 * This package contains the worker actions and their parameter interfaces used to
 * perform isolated build-time analysis of JPA entity mappings inside worker processes
 * managed by Gradle's {@link org.gradle.workers.WorkerExecutor}.
 * </p>
 * <ul>
 *     <li>{@link persist.jakarta.gradle.worker.SchemaValidationParameters} &mdash;
 *         Parameter interface carrying the persistence unit names, multi-tenant
 *         connection profiles, and discovered entity class names into the isolated
 *         worker process.</li>
 *     <li>{@link persist.jakarta.gradle.worker.SchemaValidationWorker} &mdash;
 *         {@link org.gradle.workers.WorkAction} that validates JPA entity
 *         mappings against the target database schemas across a multi-tenant matrix
 *         using an SPI-loaded {@link persistence.tools.SchemaValidator}.</li>
 *     <li>{@link persist.jakarta.gradle.worker.LintWorkParameters} &mdash;
 *         Shared parameter interface carrying the JPA version, discovered entity
 *         names, rule filters, severity overrides, provider settings, warning
 *         policy, and JSON report destination into either lint worker.</li>
 *     <li>{@link persist.jakarta.gradle.worker.AbstractLintWorker} &mdash;
 *         Shared worker pipeline that invokes a persistence-tools linter, filters
 *         diagnostics, and writes the deterministic JSON report.</li>
 *     <li>{@link persist.jakarta.gradle.worker.LintNamedQueriesWorker} &mdash;
 *         {@link org.gradle.workers.WorkAction} that delegates named query and
 *         stored procedure analysis to the SPI-loaded
 *         {@link persistence.tools.NamedQueryLinter}.</li>
 *     <li>{@link persist.jakarta.gradle.worker.EntityModelLintWorker} &mdash;
 *         {@link org.gradle.workers.WorkAction} that audits compiled entity classes
 *         for structural, mapping, and performance anti-patterns using an SPI-loaded
 *         {@link persistence.tools.EntityModelLinter}.</li>
 *     <li>{@link persist.jakarta.gradle.worker.SchemaExportParameters} &mdash;
 *         Parameter interface carrying the JPA version, export action,
 *         discovered entity class names, vendor settings, and output file
 *         location into the isolated worker process.</li>
 *     <li>{@link persist.jakarta.gradle.worker.SchemaExportWorker} &mdash;
 *         {@link org.gradle.workers.WorkAction} that exports offline SQL DDL
 *         scripts using an SPI-loaded {@link persistence.tools.SchemaExporter};
 *         delimiter and header-comment formatting is applied by a separate
 *         {@link persist.jakarta.gradle.action.PersistenceDDLPostProcessAction}.</li>
 * </ul>
 * <p>
 * Worker queues use classloader isolation for classpath projects and process
 * isolation with the required module-path and reflective-access options for
 * projects that contain {@code module-info.class}. Lint failures are checked by
 * task actions outside the workers, after JSON and optional SARIF report handling.
 * </p>
 *
 * @since 1.5.0
 * @see persist.jakarta.gradle.task.ValidatePersistenceSchema
 * @see persist.jakarta.gradle.task.LintEntityModel
 * @see persist.jakarta.gradle.task.LintNamedQueries
 * @see persist.jakarta.gradle.task.GeneratePersistenceDDL
 */
package persist.jakarta.gradle.worker
