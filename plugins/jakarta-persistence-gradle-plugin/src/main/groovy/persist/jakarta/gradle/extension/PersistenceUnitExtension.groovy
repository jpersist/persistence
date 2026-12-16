package persist.jakarta.gradle.extension

import org.gradle.api.Project
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.jvm.tasks.Jar

import javax.inject.Inject

/**
 * Per-unit DSL configuration for a single {@code <persistence-unit>} element.
 * <p>
 * Instances are created automatically by the
 * {@link org.gradle.api.NamedDomainObjectContainer} in
 * {@link PersistenceExtension#persistenceUnits}. The container entry name
 * becomes the {@code name} attribute of the persistence unit.
 * </p>
 * <p>
 * Declared as {@code abstract} so that Gradle's managed-property engine can
 * generate the backing implementation for lazy
 * {@link org.gradle.api.provider.Property} fields.
 * </p>
 *
 * @since 1.1.0
 */
abstract class PersistenceUnitExtension {

    /** The persistence-unit name used as the key in the {@link org.gradle.api.NamedDomainObjectContainer}. */
    private final String name

    /**
     * Creates a new persistence-unit configuration with the given name.
     *
     * @param name The persistence-unit name used as the container key and the
     *             {@code name} attribute in the generated XML.
     */
    @Inject
    PersistenceUnitExtension(String name) {
        this.name = name
        this.enabled.convention(true)
        this.excludedUnlistedClasses.convention(false)
        this.includeAllClasses.convention(true)
        this.classNames.convention([])
    }

    /**
     * Returns the persistence-unit name.
     * <p>
     * Read-only because it serves as the key for the
     * {@link org.gradle.api.NamedDomainObjectContainer}.
     * </p>
     *
     * @return The unit name.
     */
    @Input
    String getName() {
        return this.name
    }

    /**
     * Controls whether this persistence unit is included during descriptor
     * generation.
     * <p>
     * When set to {@code false}, the unit is excluded from the generated
     * {@code persistence.xml}, effectively skipping its generation. This
     * allows build scripts to selectively disable individual persistence
     * units without removing their configuration.
     * </p>
     * <p>
     * Defaults to {@code true}.
     * </p>
     *
     * @return The lazy property tracking the enabled flag.
     * @since 1.2.2
     */
    @Input
    abstract Property<Boolean> getEnabled()

    /**
     * The optional JPA transaction type ({@code RESOURCE_LOCAL} or {@code JTA}).
     * <p>
     * Has no default convention: when unset, the {@code transaction-type}
     * attribute is omitted when generating from scratch (allowing Jakarta EE /
     * container environments to default to {@code JTA}), or preserved as-is when
     * merging an existing template descriptor.
     * </p>
     *
     * @return The lazy property tracking the transaction type.
     */
    @Input
    @Optional
    abstract Property<String> getTransactionType()

    /**
     * An optional human-readable description for the persistence unit.
     *
     * @return The lazy property tracking the description.
     */
    @Input
    @Optional
    abstract Property<String> getDescription()

    /**
     * The fully qualified class name of the JPA persistence provider.
     *
     * @return The lazy property tracking the provider class name.
     */
    @Input
    @Optional
    abstract Property<String> getProvider()

    /**
     * The JNDI name of the data source for this persistence unit.
     * <p>
     * Whether the data source is written as {@code <jta-data-source>} or
     * {@code <non-jta-data-source>} depends on the {@link #getJta()} flag.
     * </p>
     *
     * @return The lazy property tracking the data source JNDI name.
     */
    @Input
    @Optional
    abstract Property<String> getDataSource()

    /**
     * Whether the {@link #getDataSource() data source} is JTA-managed.
     * <p>
     * When {@code true}, the data source is emitted as
     * {@code <jta-data-source>}; otherwise as {@code <non-jta-data-source>}.
     * Defaults to {@code false}.
     * </p>
     *
     * @return The lazy property tracking the JTA flag.
     */
    @Input
    @Optional
    abstract Property<Boolean> getJta()

    /**
     * A list of ORM mapping file paths to include in the persistence unit.
     *
     * @return The lazy list property tracking the mapping file paths.
     */
    @Input
    @Optional
    abstract ListProperty<String> getMappingFiles()

    /**
     * Explicit managed class names to emit as {@code <class>} elements, alongside
     * template entries and discovered classes configured for inclusion.
     *
     * @return The lazy list property tracking explicit managed class names.
     * @since 1.12.0
     */
    @Input
    @Optional
    abstract ListProperty<String> getClassNames()

    /**
     * Map tracking custom jar-file element layout translations.
     * <p>
     * Key: Project path (e.g. {@code ":ejb-module"}) or group:artifact coordinates (e.g. {@code "com.example:core"}).
     * Value: The structural path string written into the final XML tag row.
     * </p>
     *
     * @return The lazy map property tracking customized jar mappings.
     * @since 1.5.0
     */
    @Input
    @Optional
    abstract MapProperty<String, String> getJarFileMappings()

    /**
     * Whether unlisted entity classes should be excluded from the persistence unit.
     * <p>
     * Defaults to {@code false}.
     * </p>
     *
     * @return The lazy property tracking the exclude-unlisted-classes flag.
     */
    @Input
    abstract Property<Boolean> getExcludedUnlistedClasses()

    /**
     * Whether all discovered entity classes should be included in this persistence unit.
     * Explicit {@link #getClassNames()} entries and classes already present in a
     * template descriptor are retained when this is {@code false}.
     * <p>
     * Defaults to {@code true}.
     * </p>
     *
     * @return The lazy property tracking the include-all-classes flag.
     */
    @Input
    abstract Property<Boolean> getIncludeAllClasses()

    /**
     * Whether the shared (second-level) cache is enabled.
     * <p>
     * When present, the value is emitted as a {@code <shared-cache-mode>}
     * element using the corresponding uppercase XSD enum token. This property
     * has no default convention and is optional; when absent, the element is
     * omitted from the generated descriptor.
     * </p>
     *
     * @return The lazy property tracking the shared-cache-mode flag.
     */
    @Input
    @Optional
    abstract Property<String> getSharedCacheMode()

    /**
     * The Bean Validation mode ({@code AUTO}, {@code CALLBACK}, or {@code NONE}).
     * <p>
     * When present, the value is emitted as a {@code <validation-mode>}
     * element using the corresponding uppercase XSD token. This property has
     * no default convention and is optional; when absent, the element is
     * omitted from the generated descriptor.
     * </p>
     *
     * @return The lazy property tracking the validation mode.
     */
    @Input
    @Optional
    abstract Property<String> getValidationMode()

    /**
     * Vendor-specific JPA properties to include in the
     * {@code <properties>} block of the persistence unit.
     *
     * @return The lazy map property tracking the JPA properties.
     */
    @Input
    abstract MapProperty<String, String> getProperties()

    /**
     * DSL helper to add a single explicit managed class name to this persistence unit.
     *
     * @param className The fully qualified managed class name.
     * @since 1.12.0
     */
    void className(String className) {
        if (className != null && !className.trim().isEmpty()) {
            this.classNames.add(className.trim())
        }
    }

    /**
     * DSL helper to add multiple explicit managed class names to this persistence unit.
     *
     * @param classNames The fully qualified managed class names.
     * @since 1.12.0
     */
    void classNames(String... classNames) {
        if (classNames != null) {
            classNames.each { String name -> className(name) }
        }
    }

    /**
     * DSL helper to add a collection of explicit managed class names to this persistence unit.
     *
     * @param classNames The iterable of fully qualified managed class names.
     * @since 1.12.0
     */
    void classNames(Iterable<String> classNames) {
        if (classNames != null) {
            classNames.each { String name -> className(name) }
        }
    }

    /**
     * Declaratively configures a local project dependency layout mapping inside the descriptor.
     * <p>
     * Automatically hooks into the target module's standard Java Jar task lifecycle properties
     * lazily to avoid configuration-phase task ordering issues.
     * </p>
     * <p>Example usage:</p>
     * <pre>
     * jarFile(project(':ejb-module')) { jarTask -> "${jarTask.archiveBaseName.get()}.jar" }
     * </pre>
     *
     * @param project            The downstream project submodule reference.
     * @param pathConfiguration  A mapping configuration closure receiving the module's active Jar task instance.
     * @since 1.5.0
     */
    void jarFile(Project project, Closure<String> pathConfiguration) {
        project.plugins.withId('java') {
            // Locate the sibling task lazily to prevent circular configuration evaluation traps
            def jarTaskProvider = project.tasks.named('jar', Jar)

            // Wire the string calculation safely inside a lazy provider block
            this.jarFileMappings.put(project.path, jarTaskProvider.map { jarTask ->
                pathConfiguration.call(jarTask)
            })
        }
    }

    /**
     * Declaratively configures a fixed external dependency coordinate path string mapping inside the descriptor.
     * <p>Example usage:</p>
     * <pre>
     * jarFile('com.example:external-persistence', 'lib/external-persistence-custom.jar')
     * </pre>
     *
     * @param dependencyNotation  The group and artifact string coordinates (e.g. "group:artifact").
     * @param structuredPath      The complete static destination path row written inside the tag.
     * @since 1.5.0
     */
    void jarFile(String dependencyNotation, String structuredPath) {
        this.jarFileMappings.put(dependencyNotation, structuredPath)
    }

    /**
     * DSL helper to add a single vendor-specific property entry.
     * <p>
     * Example usage:
     * <pre>
     * property 'eclipselink.weaving', 'static'
     * </pre>
     * </p>
     *
     * @param key   The property name.
     * @param value The property value.
     */
    void property(String key, String value) {
        this.properties.put(key, value)
    }

    /**
     * Configures vendor-specific properties using a DSL closure.
     * <p>
     * Inside the closure, calls to {@link #property(String, String)} are
     * delegated to this extension instance:
     * <pre>
     * properties {
     *     property 'eclipselink.weaving', 'static'
     * }
     * </pre>
     * </p>
     *
     * @param closure The configuration closure applied with delegate-first strategy.
     */
    void properties(Closure<?> closure) {
        closure.setDelegate(this)
        closure.setResolveStrategy(Closure.DELEGATE_FIRST)
        closure.call()
    }
}
