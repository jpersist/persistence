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
 *     <li>{@link persist.jakarta.gradle.worker.LintNamedQueriesParameters} &mdash;
 *         Parameter interface carrying the compiled classes directory, JPA
 *         version, and linter options into the isolated worker process.</li>
 *     <li>{@link persist.jakarta.gradle.worker.LintNamedQueriesWorker} &mdash;
 *         {@link org.gradle.workers.WorkAction} that performs ASM bytecode
 *         scanning to discover {@code @NamedQuery} and
 *         {@code @NamedStoredProcedureQuery} annotations, then validates their
 *         JPQL/HQL syntax and parameter naming conventions using an ANTLR4-based
 *         parser loaded via SPI.</li>
 *     <li>{@link persist.jakarta.gradle.worker.EntityModelLintParameters} &mdash;
 *         Parameter interface carrying the active JPA version, linter options,
 *         rule filters, discovered entity classes, and JSON report destination
 *         into the isolated worker process.</li>
 *     <li>{@link persist.jakarta.gradle.worker.EntityModelLintWorker} &mdash;
 *         {@link org.gradle.workers.WorkAction} that audits compiled entity classes
 *         for structural, mapping, and performance anti-patterns using an SPI-loaded
 *         {@link persistence.tools.EntityModelLinter} and generates a JSON diagnostic report.</li>
 *     <li>{@link persist.jakarta.gradle.worker.SchemaExportParameters} &mdash;
 *         Parameter interface carrying the JPA version, export action,
 *         discovered entity class names, vendor settings, and output file
 *         location into the isolated worker process.</li>
 *     <li>{@link persist.jakarta.gradle.worker.SchemaExportWorker} &mdash;
 *         {@link org.gradle.workers.WorkAction} that exports offline SQL DDL
 *         scripts using an SPI-loaded {@link persistence.tools.SchemaExporter}.</li>
 * </ul>
 *
 * @since 1.5.0
 * @see persist.jakarta.gradle.task.ValidatePersistenceSchema
 * @see persist.jakarta.gradle.task.LintEntityModel
 * @see persist.jakarta.gradle.task.LintNamedQueries
 * @see persist.jakarta.gradle.task.GeneratePersistenceDDL
 */
package persist.jakarta.gradle.worker
