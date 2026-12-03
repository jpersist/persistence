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
 *         Per-unit configuration attributes such as provider, transaction type,
 *         data source, mapping files, JPA properties, and an {@code enabled}
 *         flag to skip generation of individual persistence units.</li>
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
 *         Configuration options for static compile-time {@code @NamedQuery} and
 *         entity model anti-pattern linters, including toggles for enabling
 *         the linter, failing the build on errors, suppressing warnings, and
 *         rule allow-list and suppression filters.</li>
 *     <li>{@link persist.jakarta.gradle.extension.DDLExtension} &mdash;
 *         Configuration options for offline SQL DDL script generation,
 *         including target database dialects, root destination directory,
 *         per-action script output settings, and global vendor-specific settings.</li>
 *     <li>{@link persist.jakarta.gradle.extension.DDLActionSpec} &mdash;
 *         Configuration specification for individual DDL export actions
 *         ({@code create}, {@code drop}, or {@code both}), including customized
 *         output file names and action-specific setting overrides.</li>
 * </ul>
 *
 * @since 1.1.0
 */
package persist.jakarta.gradle.extension
