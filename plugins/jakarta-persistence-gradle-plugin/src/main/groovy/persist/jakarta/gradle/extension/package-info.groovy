/**
 * DSL extension classes for configuring the Jakarta Persistence Gradle plugin.
 * <p>
 * This package contains the configuration model exposed to build scripts via the
 * {@code persistence} extension block. It allows declarative definition of one or
 * more JPA persistence units through a
 * {@link org.gradle.api.NamedDomainObjectContainer}, enabling the plugin to
 * generate or merge a {@code persistence.xml} descriptor at build time.
 * </p>
 * <p>
 * Key classes:
 * </p>
 * <ul>
 *     <li>{@link persist.jakarta.gradle.extension.PersistenceExtension} &mdash;
 *         Top-level extension providing the JPA specification version, XML
 *         transformer output properties for formatting the generated descriptor,
 *         and a container of named persistence-unit configurations.</li>
 *     <li>{@link persist.jakarta.gradle.extension.PersistenceUnitExtension} &mdash;
 *         Per-unit configuration attributes such as provider, optional transaction
 *         type, data source, mapping files, explicit managed classes, JPA properties,
 *         and an {@code enabled} flag to skip generation of individual persistence units.</li>
 *     <li>{@link persist.jakarta.gradle.extension.ValidationExtension} &mdash;
 *         Optional JDBC connection properties (URL, driver, user, password)
 *         used by the schema validation task. Defaults to an in-memory H2
 *         database when not configured.</li>
 *     <li>{@link persist.jakarta.gradle.extension.TenantValidationExtension} &mdash;
 *         Named DSL extension representing a single database tenant profile
 *         for multi-tenant schema validation, carrying its own JDBC
 *         connection properties inside the {@code validation.tenants}
 *         container.</li>
 *     <li>{@link persist.jakarta.gradle.extension.LinterExtension} &mdash;
 *         Configuration options for static compile-time named-query, stored
 *         procedure, and entity model linters, including rule allow- and deny-lists,
 *         per-rule severity overrides, warning filtering, optional SARIF reports, and a
 *         post-report failure check controlled by {@code failOnError}.</li>
 *     <li>{@link persist.jakarta.gradle.extension.DDLExtension} &mdash;
 *         Configuration options for offline SQL DDL script generation,
 *         including target database dialects, output paths, global delimiter and
 *         header comment defaults, and vendor-specific settings.</li>
 *     <li>{@link persist.jakarta.gradle.extension.DDLActionContainer} &mdash;
 *         Nested DSL builder for registering {@code create}, {@code drop}, and
 *         {@code both} DDL actions.</li>
 *     <li>{@link persist.jakarta.gradle.extension.DDLActionSpec} &mdash;
 *         Configuration specification for individual DDL export actions
 *         ({@code create}, {@code drop}, or {@code both}), including customized
 *         output file names, delimiter and header-comment overrides, and
 *         action-specific settings that take precedence over global settings.</li>
 * </ul>
 *
 * @since 1.1.0
 */
package persist.jakarta.gradle.extension
