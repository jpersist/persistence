package persist.jakarta.gradle.extension

import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional

import javax.inject.Inject

/**
 * Named DSL extension for managing static compile-time query and entity model verification linters.
 *
 * @since 1.6.0
 */
abstract class LinterExtension {

    /**
     * Toggles whether the static @NamedQuery and entity model analysis tasks should execute.
     * <p>Defaults to {@code true}.</p>
     *
     * @return The lazy property tracking the linter activation state.
     */
    @Input
    abstract Property<Boolean> getEnabled()

    /**
     * Toggles whether discovering a query syntax error or entity model anti-pattern
     * should immediately fail the Gradle build execution pass.
     * <p>Defaults to {@code true}. When set to {@code false}, errors are logged as warnings.</p>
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
     * Optional allow-list of specific entity model rule IDs to enforce
     * (e.g., {@code ['JPA001', 'JPA002', 'JPA005']}). When empty, all rules are active.
     *
     * @return The lazy set property tracking included entity model lint rule IDs.
     * @since 1.10.0
     */
    @Input
    @Optional
    abstract SetProperty<String> getIncludedRules()

    /**
     * Optional set of rule IDs to suppress during entity model linting
     * (e.g., {@code ['JPA003', 'JPA007']}).
     *
     * @return The lazy set property tracking excluded entity model lint rule IDs.
     * @since 1.10.0
     */
    @Input
    @Optional
    abstract SetProperty<String> getExcludedRules()

    /**
     * Vendor-specific configuration settings forwarded to underlying
     * {@link persistence.tools.spi.NamedObjectParserFactory} and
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
     * Accepted severity levels are {@code ERROR}, {@code WARNING}, and {@code INFO} (case-insensitive).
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
     * @param level  The target severity level ({@code "ERROR"}, {@code "WARNING"}, or {@code "INFO"}).
     * @since 1.12.0
     */
    void severity(String ruleId, String level) {
        if (ruleId != null && !ruleId.trim().isEmpty() && level != null && !level.trim().isEmpty()) {
            this.severityOverrides.put(ruleId.trim(), level.trim())
        }
    }

}
