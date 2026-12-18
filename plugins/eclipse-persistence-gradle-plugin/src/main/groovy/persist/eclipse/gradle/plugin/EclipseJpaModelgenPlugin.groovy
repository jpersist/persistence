package persist.eclipse.gradle.plugin

import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.process.CommandLineArgumentProvider
import persist.eclipse.gradle.extension.EclipselinkExtension

/**
 * Main entry point for the EclipseLink JPA Modelgen Processor Plugin.
 * <p>
 * This plugin automates the generation of the JPA static canonical metamodel using
 * the EclipseLink JpaModelgen Annotation Processor. It applies the standard
 * Gradle {@link org.gradle.api.plugins.JavaPlugin}, provisions the required processing
 * dependencies safely using {@code defaultDependencies}, dynamically injects
 * compiler arguments targeting the appropriate <code>persistence.xml</code> configuration file path,
 * and registers the annotation processor generated source directory into each source set
 * so that IDEs such as Eclipse and IntelliJ can compile and link the generated static
 * metamodel classes (e.g.&nbsp;{@code Customer_.java}) seamlessly.
 * </p>
 * <p>
 * <b>Since 1.5.1:</b> The plugin now automatically detects and resolves localized ORM mapping
 * descriptors ({@code META-INF/orm.xml} and {@code META-INF/eclipselink-orm.xml}) relative to
 * the configured {@code persistence.xml} location. When present, these descriptors are passed
 * to the annotation processor via the {@code -Aeclipselink.ormxml.location} and
 * {@code -Aeclipselink.eclipselink-ormxml.location} compiler arguments, enabling correct metamodel
 * generation for projects that use external ORM mapping files.
 * </p>
 * <p>
 * <b>Since 1.5.2:</b> The default {@code org.eclipse.persistence.jpa.modelgen.processor}
 * annotation processor dependency is now added conditionally — only when the user has not
 * declared any custom annotation processor dependencies in the corresponding
 * {@code annotationProcessor} configuration. This allows projects to substitute or override
 * the default processor without conflicts. Additionally, the ORM descriptor compiler argument
 * keys have been corrected from {@code -Aeclipselink.ormxml} and
 * {@code -Aeclipselink.eclipselink-ormxml} to {@code -Aeclipselink.ormxml.location} and
 * {@code -Aeclipselink.eclipselink-ormxml.location} respectively.
 * </p>
 * <p>
 * <b>Since 1.7.0:</b> The default annotation processor dependency is now added to the
 * unified global {@code modelgenProcessor} configuration container (registered by
 * {@link persist.jakarta.gradle.plugin.JakartaPersistencePlugin}) instead of the
 * per-source-set {@code annotationProcessor} configuration. The fallback only fires when
 * the {@code modelgenProcessor} configuration exists and contains no user-declared
 * dependencies, allowing user overrides inside {@code modelgenProcessor} to propagate
 * cleanly and safely skip the built-in default.
 * </p>
 * <p>
 * <b>Since 1.13.0:</b> Replaces {@code afterEvaluate} with Configuration Cache-safe
 * {@code defaultDependencies} on {@code modelgenProcessor}, automatically propagates the version
 * declared on {@code org.eclipse.persistence.jpa} or {@code eclipselink} when no BOM is used,
 * supports overriding via {@code eclipselink.<sourceSet>.jpaModelgen.processorArtifact}, and
 * idempotently registers the {@code eclipselink} extension container.
 * </p>
 *
 * @see EclipselinkExtension
 */
class EclipseJpaModelgenPlugin implements Plugin<Project> {

    private static final String ECLIPSELINK_GROUP = 'org.eclipse.persistence'
    private static final String ECLIPSELINK_PROCESSOR = 'org.eclipse.persistence:org.eclipse.persistence.jpa.modelgen.processor'
    private static final List<String> ECLIPSELINK_ARTIFACTS = ['org.eclipse.persistence.jpa', 'eclipselink']

    /**
     * Applies the EclipseLink JPA Modelgen annotation processor configuration to the target project.
     * <p>
     * Registers the {@code eclipselink} extension container, wires per-source-set
     * compiler arguments for {@code persistence.xml} and ORM descriptor discovery,
     * and provisions the default annotation processor dependency via the
     * {@code modelgenProcessor} configuration when no user override is present.
     * </p>
     *
     * @param project The target Gradle project.
     */
    @Override
    void apply(Project project) {
        project.plugins.apply(JavaPlugin)

        def objects = project.objects

        // Idempotently retrieve or register the 'eclipselink' NamedDomainObjectContainer
        def container =
            project.extensions.findByName('eclipselink') as NamedDomainObjectContainer<EclipselinkExtension>
        if (container == null) {
            container = project.objects.domainObjectContainer(EclipselinkExtension)
            project.extensions.add('eclipselink', container)
        }

        // Automatically listen for source sets to prepopulate conventions and wire dependencies
        project.extensions.getByType(SourceSetContainer).configureEach { sourceSet ->
            // Automatically initialize a configuration instance inside the container matching the source set name
            // (e.g., this instantly builds 'eclipselink.main' and 'eclipselink.test')
            EclipselinkExtension extension = container.maybeCreate(sourceSet.name)

            // Locate the native processResources task and map its destinationDirectory safely via ObjectFactory
            def processResourcesName = sourceSet.processResourcesTaskName
            def processResourcesProvider = project.tasks.named(processResourcesName, ProcessResources)
            def processResourcesDestinationDir = processResourcesProvider.flatMap { task ->
                objects.directoryProperty().fileValue(task.destinationDir)
            }

            // Default persistenceXml convention to the processed resources output (includes generated/merged descriptors)
            extension.jpaModelgen { jpaModelgen ->
                jpaModelgen.resourcesDirectory.convention(processResourcesDestinationDir)
            }

            // Explicitly expose the standard annotation processor source folder to the Java source set path.
            // This ensures the Eclipse IDE compiles and links generated static metamodels (e.g. Customer_.java) seamlessly.
            sourceSet.java.srcDir(
                project.layout.buildDirectory.dir("generated/sources/annotationProcessor/${sourceSet.java.name}/${sourceSet.name}")
            )

            // Safely configure JavaCompile arguments using the source-set-specific path
            project.tasks.named(sourceSet.compileJavaTaskName, JavaCompile) { compileTask ->
                // Ensure processResources (and any upstream descriptor generation) completes before compileJava
                compileTask.dependsOn(processResourcesName)

                // Use a lazy CommandLineArgumentProvider (Configuration Cache safe, captures no Project reference)
                def persistenceXmlProp = extension.jpaModelgen.resourcesDirectory.file('META-INF/persistence.xml')
                def optionsProp = extension.jpaModelgen.options

                compileTask.inputs.property("eclipselinkModelgenOptions", optionsProp)

                compileTask.options.compilerArgumentProviders.add(new CommandLineArgumentProvider() {

                    @Override
                    Iterable<String> asArguments() {
                        File pXmlFile = persistenceXmlProp.get().asFile
                        List<String> argsList = ["-Aeclipselink.persistencexml=${pXmlFile.absolutePath}".toString()]

                        optionsProp.getOrElse([:]).each { String key, String value ->
                            argsList.add("-A${key}=${value}".toString())
                        }

                        return argsList
                    }

                })
            }
        }

        // Lazily provision the default processor when modelgenProcessor has no user-declared dependencies
        project.configurations.matching { it.name == 'modelgenProcessor' }.configureEach { config ->
            config.defaultDependencies { deps ->
                String notation = container.find { it.name == 'main' }?.jpaModelgen?.processorArtifact?.orNull?.trim()
                if (!notation) {
                    notation = resolveDefaultProcessor(project)
                }
                deps.add(project.dependencies.create(notation))
            }
        }
    }

    /**
     * Inspects declared dependencies in {@code jpa}, {@code compileOnly}, {@code compileOnlyApi},
     * and {@code implementation} configurations to resolve the EclipseLink metamodel processor
     * coordinate, propagating the declared version from {@code org.eclipse.persistence.jpa}
     * or {@code eclipselink} when present.
     *
     * @param project The target Gradle project.
     * @return The resolved Maven coordinate notation for the EclipseLink annotation processor
     *         (with {@code :<version>} appended when declared on a matching dependency).
     */
    private static String resolveDefaultProcessor(Project project) {
        List<String> candidateConfigs = ['jpa', 'compileOnly', 'compileOnlyApi', 'implementation']
        return candidateConfigs.findResult(ECLIPSELINK_PROCESSOR) { configName ->
            project.configurations.find { it.name == configName }?.dependencies?.findResult { dep ->
                if (dep.group == ECLIPSELINK_GROUP && dep.name in ECLIPSELINK_ARTIFACTS) {
                    return dep.version ? "${ECLIPSELINK_PROCESSOR}:${dep.version}".toString() : ECLIPSELINK_PROCESSOR
                }
                return null
            }
        }
    }

}
