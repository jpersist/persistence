package persist.eclipse.gradle.plugin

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
 * dependencies safely using a lazy version fallback mechanism, dynamically injects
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
 *
 * @see EclipselinkExtension
 */
class EclipseJpaModelgenPlugin implements Plugin<Project> {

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

        // 1. Create a NamedDomainObjectContainer using Gradle's ObjectFactory
        def container = project.objects.domainObjectContainer(EclipselinkExtension)

        // 2. Expose the container as the top-level 'eclipselink' extension block
        project.extensions.add('eclipselink', container)

        // 3. Automatically listen for source sets to prepopulate conventions and wire dependencies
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
                jpaModelgen.persistenceXml.convention(
                    processResourcesDestinationDir.map { dir -> dir.file('META-INF/persistence.xml') }
                )
            }

            // Explicitly expose the standard annotation processor source folder to the Java source set path.
            // This ensures the Eclipse IDE compiles and links generated static metamodels (e.g. Customer_.java) seamlessly.
            sourceSet.java.srcDir(project.layout.buildDirectory.dir("generated/sources/annotationProcessor/java/${sourceSet.name}"))

            // 4. Safely configure JavaCompile arguments using the source-set-specific path
            project.tasks.named(sourceSet.compileJavaTaskName, JavaCompile) { compileTask ->
                // Ensure processResources (and any upstream descriptor generation) completes before compileJava
                compileTask.dependsOn(processResourcesName)

                // Use a lazy CommandLineArgumentProvider (Configuration Cache safe, captures no Project reference)
                def persistenceXmlProp = extension.jpaModelgen.persistenceXml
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

        // Sync fallback directly to the unified global configuration container
        project.afterEvaluate {
            def globalConfigName = 'modelgenProcessor'
            if (project.configurations.names.contains(globalConfigName)) {
                project.configurations.named(globalConfigName).configure { config ->
                    if (config.dependencies.isEmpty()) {
                        project.dependencies.add(globalConfigName, 'org.eclipse.persistence:org.eclipse.persistence.jpa.modelgen.processor')
                    }
                }
            }
        }
    }

}
