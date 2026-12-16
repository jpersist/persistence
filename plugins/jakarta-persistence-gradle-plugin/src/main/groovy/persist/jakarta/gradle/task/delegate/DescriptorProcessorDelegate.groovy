package persist.jakarta.gradle.task.delegate

import persist.jakarta.gradle.extension.PersistenceUnitExtension

/**
 * Strategy interface governing the descriptor generation and merge phases
 * for individual JPA specification versions.
 * <p>
 * Each implementation handles a specific set of JPA specification versions
 * and is resolved at runtime via
 * {@link persist.jakarta.gradle.task.registry.JPAVersionStrategyRegistry}.
 * </p>
 *
 * @since 1.4.0
 * @see AbstractDescriptorProcessorDelegate
 */
interface DescriptorProcessorDelegate {

    /**
     * Processes the persistence descriptor by either merging an existing
     * source file or generating a new one from scratch. During a merge, existing
     * template classes are retained, explicit configured classes are added, and
     * discovered classes are added only for units with {@code includeAllClasses}
     * enabled; an unset transaction type leaves the template attribute unchanged.
     *
     * @param source          The user-provided source descriptor, or {@code null} for generation mode.
     * @param target          The destination file to write.
     * @param managedClasses  The list of discovered managed JPA class names, included according to each unit's configuration.
     * @param resolvedJars    The list of resolved JAR file names.
     * @param configuredUnits The persistence-unit extension configurations, including optional overrides and explicit classes.
     * @param settings        The XML transformer output property overrides.
     * @param xmlVersion      The JPA specification version for the root element.
     */
    void process(File source, File target, List<String> managedClasses,
                 List<String> resolvedJars, List<PersistenceUnitExtension> configuredUnits,
                 Map<String, String> settings, String xmlVersion)

    /**
     * Returns the list of JPA specification versions supported by this delegate.
     *
     * @return A non-empty list of version strings (e.g. {@code ["3.0", "3.1"]}).
     */
    List<String> getSupportedVersions()

}
