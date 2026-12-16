/**
 * Gradle plugin implementation for Jakarta Persistence (JPA) integration.
 * <p>
 * This package provides the core plugin that automates JPA descriptor management
 * at build time:
 * </p>
 * <ul>
 *     <li>{@link persist.jakarta.gradle.plugin.JakartaPersistencePlugin}
 *         ({@code io.github.jpersist.jpa}) &mdash;
 *         Registers the {@code persistence} extension DSL, the {@code jpa} and
 *         {@code jarFile} dependency configurations, and the
 *         {@code processPersistenceDescriptor} task that generates or merges the
 *         final {@code persistence.xml} into the build output. Supports
 *         skipping generation of individual persistence units, customizing
 *         the XML output formatting via transformer properties, smoothly
 *         extending the extra configurations of the
 *         {@link org.gradle.api.plugins.JavaLibraryPlugin java-library} plugin
 *         when it is applied, and automatically registering persistence units
 *         found in a user-provided {@code persistence.xml} template.
 *         Additionally registers a {@code validatePersistenceSchema} task for
 *         schema validation using an isolated worker process, a
 *         {@code generateJPAGraalVMMetadata} task for generating GraalVM
 *         native image reflection and resource configurations, a
 *         {@code lintEntityModel} task for auditing compiled JPA entities for
 *         structural and mapping anti-patterns, a
 *         {@code lintNamedQueries} task for static compile-time verification
 *         of {@code @NamedQuery} and {@code @NamedStoredProcedureQuery}
 *         definitions, and a {@code generatePersistenceDDL} task for offline
 *         SQL DDL script generation. Lint tasks write JSON diagnostics and
 *         optionally SARIF reports under {@code build/reports/persistence};
 *         a separate post-report action applies the {@code failOnError} policy.
 *         DDL aggregation tasks create per-dialect, per-action exporters that
 *         write under {@code build/generated/ddl/<sourceSet>} by default, then
 *         apply configured delimiter and header-comment formatting. Global
 *         DDL settings can be overridden by action-specific settings.</li>
 * </ul>
 * <p>
 * The plugin is designed as a replacement for the deprecated
 * {@code persistence-gradle-plugin} and is fully compliant with Gradle's
 * Configuration Cache.
 * </p>
 *
 * @since 1.1.0
 */
package persist.jakarta.gradle.plugin
