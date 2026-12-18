package persist.eclipse.gradle.extension

import org.gradle.api.Action
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.ProjectLayout
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property

import javax.inject.Inject

/**
 * Holds specific configuration attributes for the EclipseLink Canonical Model Generator.
 * <p>
 * This class exposes lazy properties to manage the resource directory containing
 * {@code META-INF/persistence.xml}, extra annotation processor options, and an optional
 * override for the default annotation processor coordinate. It is declared as an
 * {@code abstract} class to allow Gradle's runtime orchestration engine to intercept
 * property tracking and decoration APIs natively.
 * </p>
 *
 * @since 1.0.0
 */
abstract class JpaModelgenExtension {

    /**
     * Configures the lazy directory property pointing to the resources root directory
     * containing {@code META-INF/persistence.xml} (and optional localized {@code orm.xml} descriptors).
     * <p>
     * Defaults to the destination directory of the source set's {@code processResources} task
     * (which includes generated or merged persistence descriptors). Managed as a
     * {@link DirectoryProperty} to defer file resolution until execution phase, keeping build
     * operations safe for the Gradle Configuration Cache.
     * </p>
     *
     * @return The lazy directory property tracking the persistence resources root.
     */
    final DirectoryProperty resourcesDirectory

    /**
     * Configures the lazy file property location mapping to the target {@code persistence.xml}.
     * <p>
     * Managed as a {@link RegularFileProperty} to delay actual file handle resolution until
     * execution phase, keeping build operations safe for the Gradle Configuration Cache.
     * </p>
     *
     * @return The lazy file property tracking the persistence configuration.
     * @deprecated Use {@link #getResourcesDirectory()} instead so {@code META-INF/persistence.xml}
     *             is resolved relative to the processed resources directory.
     */
    @Deprecated
    final RegularFileProperty persistenceXml

    /**
     * Optional override for the default annotation processor Maven coordinate provisioned into
     * the {@code modelgenProcessor} configuration when no custom processor dependency is declared.
     * <p>
     * When unset, {@link persist.eclipse.gradle.plugin.EclipseJpaModelgenPlugin} provisions
     * {@code org.eclipse.persistence:org.eclipse.persistence.jpa.modelgen.processor}, propagating
     * the version declared on {@code org.eclipse.persistence.jpa} or {@code eclipselink} when present.
     * </p>
     *
     * @return A lazy property holding the overriding Maven coordinate notation
     *         (e.g., {@code "org.eclipse.persistence:org.eclipse.persistence.jpa.modelgen.processor:4.0.5"}).
     * @since 1.13.0
     */
    final Property<String> processorArtifact

    /**
     * Additional compiler annotation processor options passed to the EclipseLink
     * {@code CanonicalModelProcessor} as {@code -A<key>=<value>} arguments.
     *
     * @return The lazy map property tracking processor options.
     * @since 1.9.2
     */
    final MapProperty<String, String> options

    /**
     * Internal tracking reference to the layout structure of the host Gradle project module.
     */
    private final ProjectLayout layout

    /**
     * Constructs a new {@code JpaModelgenExtension} instance.
     * <p>
     * Uses dependency injection to provision critical Gradle infrastructure services safely
     * without leaking temporary or mutable build state handles.
     * </p>
     *
     * @param objects The injected object factory used to instantiate tracking properties.
     * @param layout  The injected project layout used to resolve file pathways.
     */
    @Inject
    JpaModelgenExtension(ObjectFactory objects, ProjectLayout layout) {
        this.layout = layout
        this.resourcesDirectory = objects.directoryProperty()
        this.persistenceXml = objects.fileProperty()
        this.processorArtifact = objects.property(String)
        this.options = objects.mapProperty(String, String).convention([:])
    }

    /**
     * Operator overload shortcut allowing developers to assign {@link #getResourcesDirectory()}
     * using a project-relative Groovy String path syntax.
     * <p>
     * For example, in a consumer build script:
     * <pre>
     * jpaModelgen {
     *     resourcesDirectory = 'src/custom/resources'
     * }
     * </pre>
     * </p>
     *
     * @param path The project-relative directory pathway configuration string.
     */
    void setResourcesDirectory(String path) {
        resourcesDirectory.set(layout.projectDirectory.dir(path))
    }

    /**
     * Operator overload shortcut allowing developers to assign the {@code persistence.xml} location
     * using a simple Groovy String path syntax.
     * <p>
     * For example, in a consumer build script:
     * <pre>
     * jpaModelgen {
     *     persistenceXml = 'src/custom/resources/META-INF/persistence.xml'
     * }
     * </pre>
     * </p>
     *
     * @param path The project-relative file pathway configuration string.
     * @deprecated Use {@link #setResourcesDirectory(String)} instead.
     */
    @Deprecated
    void setPersistenceXml(String path) {
        persistenceXml.set(layout.projectDirectory.file(path))
    }

    /**
     * Appends a single annotation processor option key-value pair.
     *
     * @param key   The option key (without the {@code -A} prefix, e.g. {@code "eclipselink.canonicalmodel.suffix"}).
     * @param value The option value.
     * @since 1.9.2
     */
    void option(String key, String value) {
        options.put(key, value)
    }

    /**
     * Replaces all configured annotation processor options with the entries in the given map.
     *
     * @param values Map of processor option key-value pairs.
     * @since 1.9.2
     */
    void setOptions(Map<String, String> values) {
        options.set(values)
    }

}

/**
 * Source set specific configuration container for EclipseLink tools.
 * <p>
 * This class is managed inside a {@link org.gradle.api.NamedDomainObjectContainer}, which automatically
 * instantiates and seeds a distinct configuration sandbox context for every active project source set layout
 * (such as {@code main}, {@code test}, or custom variants like {@code integrationTest}).
 * </p>
 *
 * @since 1.0.0
 */
abstract class EclipselinkExtension {

    /**
     * The name of the tracking source set associated with this specific domain configuration block.
     * <p>
     * Populated automatically by Gradle's container instantiation engine matching the container key.
     * </p>
     *
     * @return The name string identifying the associated source set.
     */
    final String name

    /**
     * The JPA Modelgen processing configuration sub-block parameters allocated to this source set layer.
     *
     * @return The canonical model generation configuration block instance.
     */
    final JpaModelgenExtension jpaModelgen

    /**
     * Constructs a new {@code EclipselinkExtension} instance.
     * <p>
     * Configures the named sub-scope context and instantiates structural inner configuration extensions
     * using the injected {@link ObjectFactory} service wrapper.
     * </p>
     *
     * @param name    The name of the source set block.
     * @param objects The injected object factory for creating nested extension abstractions.
     */
    @Inject
    EclipselinkExtension(String name, ObjectFactory objects) {
        this.name = name
        this.jpaModelgen = objects.newInstance(JpaModelgenExtension)
    }

    /**
     * Configures the JPA static metamodel generation options for this source set scope via a DSL configuration closure.
     * <p>
     * For example, inside a multi-source set configuration build:
     * <pre>
     * eclipselink {
     *     main {
     *         jpaModelgen {
     *             resourcesDirectory = 'src/main/resources'
     *             processorArtifact = 'org.eclipse.persistence:org.eclipse.persistence.jpa.modelgen.processor:4.0.5'
     *         }
     *     }
     * }
     * </pre>
     * </p>
     *
     * @param action The configuration action mapping execution targets to {@link JpaModelgenExtension}.
     */
    void jpaModelgen(Action<? super JpaModelgenExtension> action) {
        action.execute(jpaModelgen)
    }

}
