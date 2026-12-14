package persist.jakarta.gradle.extension

import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional

import javax.inject.Inject

/**
 * Named DSL extension for configuring static compile-time named-query, stored
 * procedure, and entity model linters, including rule filters, severity overrides,
 * and optional SARIF reports.
 *
 * @since 1.6.0
 */
abstract class LinterExtension {

    /**
     * Toggles whether the named-query/stored-procedure and entity model analysis tasks should execute.
     * <p>Defaults to {@code true}.</p>
     *
     * @return The lazy property tracking the linter activation state.
     */
    @Input
    abstract Property<Boolean> getEnabled()

    /**
     * Toggles whether the post-lint failure check fails the Gradle build when the
     * generated diagnostic report contains errors.
     * <p>Defaults to {@code true}. When set to {@code false}, the post-task check logs the error
     * count as a warning instead of failing the build; diagnostic severities remain unchanged.</p>
     *
     * @return The lazy property tracking the build failure strategy on errors.
     */
    @Input
    abstract Property<Boolean> getFailOnError()

    /**
     * Toggles whether sub-critical semantic validation warnings should be muted.
     * <p>Defaults to {@code false}.</p>
     *
     * @return The lazy property tracking the warning suppression strategy.
     */
    @Input
    abstract Property<Boolean> getIgnoreWarnings()

    /**
     * Optional allow-list of rule IDs to enforce for named-query and entity model
     * analysis (e.g., {@code ['JPA001', 'JPA-Q002']}). When empty, all rules are active.
     *
     * @return The lazy set property tracking included lint rule IDs.
     * @since 1.10.0
     */
    @Input
    @Optional
    abstract SetProperty<String> getIncludedRules()

    /**
     * Optional set of rule IDs to suppress during named-query and entity model
     * linting (e.g., {@code ['JPA003', 'JPA-Q007']}).
     *
     * @return The lazy set property tracking excluded lint rule IDs.
     * @since 1.10.0
     */
    @Input
    @Optional
    abstract SetProperty<String> getExcludedRules()

    /**
     * Vendor-specific configuration settings forwarded to underlying
     * {@link persistence.tools.spi.NamedQueryLinterFactory} and
     * {@link persistence.tools.spi.EntityModelLinterFactory} (e.g.&nbsp;
     * {@code hibernate.dialect}, {@code hibernate.jpa.compliance.query}).
     * <p>Defaults to an empty map.</p>
     *
     * @return The lazy map property tracking custom linter provider settings.
     * @since 1.9.0
     */
    @Input
    @Optional
    abstract MapProperty<String, Object> getSettings()

    /**
     * Per-rule severity overrides keyed by rule identifier (e.g., {@code ['JPA006': 'ERROR', 'JPA003': 'WARNING']}).
     * <p>
     * Accepted severity levels are {@code ERROR}, {@code WARNING}, {@code INFO}, and {@code OFF}
     * (case-insensitive). {@code OFF} suppresses diagnostics for the matching rule.
     * </p>
     *
     * @return The lazy map property tracking per-rule severity overrides.
     * @since 1.12.0
     */
    @Input
    @Optional
    abstract MapProperty<String, String> getSeverityOverrides()

    /**
     * Controls whether SARIF 2.1.0 diagnostic reports ({@code *.sarif}) are emitted
     * alongside the standard JSON reports for {@code lintEntityModel} and {@code lintNamedQueries}.
     * <p>
     * Defaults to {@code true}.
     * </p>
     *
     * @return The lazy property tracking whether SARIF report generation is enabled.
     * @since 1.12.0
     */
    @Input
    abstract Property<Boolean> getSarifEnabled()

    /**
     * Creates a new {@code LinterExtension} instance with default convention values.
     *
     * @since 1.12.0
     */
    @Inject
    LinterExtension() {
        this.enabled.convention(true)
        this.failOnError.convention(true)
        this.ignoreWarnings.convention(false)
        this.includedRules.convention([])
        this.excludedRules.convention([])
        this.settings.convention([:])
        this.severityOverrides.convention([:])
        this.sarifEnabled.convention(true)
    }

    /**
     * Convenience DSL helper to override the severity level of a single lint rule.
     *
     * @param ruleId The rule identifier (e.g., {@code "JPA006"} or {@code "JPA-Q002"}).
     * @param level  The target severity level ({@code "ERROR"}, {@code "WARNING"}, {@code "INFO"}, or {@code "OFF"}).
     * @since 1.12.0
     */
    void severity(String ruleId, String level) {
        if (ruleId != null && !ruleId.trim().isEmpty() && level != null && !level.trim().isEmpty()) {
            this.severityOverrides.put(ruleId.trim(), level.trim())
        }
    }

}
