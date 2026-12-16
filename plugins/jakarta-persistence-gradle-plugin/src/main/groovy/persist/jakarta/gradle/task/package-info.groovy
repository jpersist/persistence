/**
 * Custom Gradle task implementations for Jakarta Persistence descriptor processing.
 * <p>
 * This package contains the task classes that perform the actual
 * {@code persistence.xml} generation and merging work orchestrated by the
 * Jakarta Persistence plugin.
 * </p>
 * <ul>
 *     <li>{@link persist.jakarta.gradle.task.ProcessPersistenceDescriptor} &mdash;
 *         Generates a new {@code persistence.xml} from the plugin extension DSL
 *         or merges an existing user-provided descriptor with extension-defined
 *         overrides and resolved {@code jar-file} entries. Disabled persistence
 *         units are automatically excluded, and the final output is formatted
 *         according to configurable transformer properties. Processing is
 *         delegated to version-specific strategy implementations resolved via
 *         {@link persist.jakarta.gradle.task.registry.JPAVersionStrategyRegistry}.</li>
 *     <li>{@link persist.jakarta.gradle.task.ValidatePersistenceSchema} &mdash;
 *         Boots an isolated JVM worker process to validate that JPA entity
 *         configurations match the database schema. Uses worker isolation
 *         (modular JPMS process isolation or classloader isolation) via Gradle's
 *         {@link org.gradle.workers.WorkerExecutor} and delegates
 *         the actual validation to
 *         {@link persist.jakarta.gradle.worker.SchemaValidationWorker}.</li>
 *     <li>{@link persist.jakarta.gradle.task.GenerateJPAGraalVMMetadata} &mdash;
 *         Generates GraalVM native image metadata configuration files
 *         ({@code reflect-config.json} and {@code resource-config.json})
 *         containing all discovered JPA entity metadata classes and mapping
 *         resources to support ahead-of-time (AOT) compilation and reflection.</li>
 *     <li>{@link persist.jakarta.gradle.task.LintEntityModel} &mdash;
 *         Inspects compiled JPA entity classes using {@link persistence.tools.EntityModelLinter}
 *         to detect mapping, structural, and performance anti-patterns. Shares
 *         task inputs, worker setup, and JSON/SARIF report outputs through
 *         {@link persist.jakarta.gradle.task.AbstractLintTask}; the worker writes
 *         diagnostics, while attached post-task actions generate SARIF and check
 *         {@code failOnError}.</li>
 *     <li>{@link persist.jakarta.gradle.task.LintNamedQueries} &mdash;
 *         Performs static compile-time verification of {@code @NamedQuery} and
 *         {@code @NamedStoredProcedureQuery} definitions through the shared
 *         {@link persist.jakarta.gradle.task.AbstractLintTask} pipeline and an
 *         isolated {@link persist.jakarta.gradle.worker.LintNamedQueriesWorker}.</li>
 *     <li>{@link persist.jakarta.gradle.task.GeneratePersistenceDDL} &mdash;
 *         Exports offline SQL DDL scripts ({@code CREATE}, {@code DROP}, or
 *         {@code BOTH}) from compiled JPA entities without requiring a live
 *         database connection. Uses worker isolation and delegates script
 *         generation to {@link persist.jakarta.gradle.worker.SchemaExportWorker};
 *         a post-task action can apply the configured delimiter and header comment.</li>
 * </ul>
 *
 * @since 1.1.0
 * @see persist.jakarta.gradle.task.delegate
 * @see persist.jakarta.gradle.task.registry
 */
package persist.jakarta.gradle.task
