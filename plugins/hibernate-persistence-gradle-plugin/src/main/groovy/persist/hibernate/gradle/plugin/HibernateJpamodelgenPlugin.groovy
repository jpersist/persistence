package persist.hibernate.gradle.plugin

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.process.CommandLineArgumentProvider
import persist.hibernate.gradle.extension.HibernateExtension
import persist.hibernate.gradle.extension.ModelgenExtension
import persist.jakarta.gradle.plugin.JakartaPersistencePlugin

/**
 * Main entry point for the Hibernate JPA &amp; Jakarta Data Modelgen Processor Plugin.
 * <p>
 * This plugin applies the {@link org.gradle.api.plugins.JavaPlugin}, idempotently registers
 * the root {@code hibernate} extension block ({@link HibernateExtension}), exposes generated
 * annotation processor source directories into each project source set for seamless IDE
 * indexing, and binds {@link ModelgenExtension} compiler options lazily onto all
 * {@link JavaCompile} tasks.
 * </p>
 * <p>
 * <b>Since 1.5.2:</b> The default annotation processor dependency is added conditionally —
 * only when the user has not declared custom annotation processor dependencies, allowing
 * projects to substitute or override the default processor without conflicts.
 * </p>
 * <p>
 * <b>Since 1.7.0:</b> The default annotation processor dependency is provisioned onto the
 * unified global {@code modelgenProcessor} configuration container (registered by
 * {@link persist.jakarta.gradle.plugin.JakartaPersistencePlugin}) via
 * {@code defaultDependencies}, avoiding {@code afterEvaluate} timing issues and preserving
 * Configuration Cache compatibility.
 * </p>
 * <p>
 * <b>Since 1.13.0:</b> Automatically selects {@code org.hibernate.orm:hibernate-jpamodelgen}
 * for Hibernate ORM 6.x or {@code org.hibernate.orm:hibernate-processor} for Hibernate ORM 7.0+
 * (unless overridden via {@link ModelgenExtension#getProcessorArtifact()}), and translates
 * {@link ModelgenExtension} flags ({@code suppressJakartaData}, {@code addGeneratedAnnotation},
 * {@code addGenerationDate}) into {@code -A} {@code javac} annotation processor options for
 * Jakarta Persistence ({@code Entity_}) and Jakarta Data ({@code _Entity} and
 * {@code @Repository}) generation.
 * </p>
 *
 * @see HibernateExtension
 * @see ModelgenExtension
 * @see HibernatePersistencePlugin
 */
class HibernateJpamodelgenPlugin implements Plugin<Project> {

    private static final String HIBERNATE_5_GROUP = 'org.hibernate'
    private static final String HIBERNATE_GROUP = 'org.hibernate.orm'
    private static final String HIBERNATE_5_PROCESSOR = 'org.hibernate:hibernate-jpamodelgen'
    private static final String HIBERNATE_6_PROCESSOR = 'org.hibernate.orm:hibernate-jpamodelgen'
    private static final String HIBERNATE_7_PROCESSOR = 'org.hibernate.orm:hibernate-processor'

    /**
     * Applies the Hibernate JPA and Jakarta Data annotation processor configuration to the target project.
     * <p>
     * Registers or retrieves the {@code hibernate} extension, exposes the annotation processor
     * generated source directory for each source set, provisions the version-appropriate default
     * processor on {@code modelgenProcessor} when no user override is present, and binds
     * {@link ModelgenCompilerArgumentProvider} to {@link JavaCompile} tasks.
     * </p>
     *
     * @param project The target Gradle project.
     */
    @Override
    void apply(Project project) {
        project.plugins.apply(JavaPlugin)

        def hibernate = JakartaPersistencePlugin.findOrCreateExtension(project, 'hibernate', HibernateExtension)
        def modelgen = hibernate.modelgen

        // Fetch the project sourceSets container extension
        def sourceSets = project.extensions.getByType(SourceSetContainer)

        // Automatically and lazily iterate over all source sets configured in the module
        sourceSets.configureEach { sourceSet ->
            // Expose the annotation processor source folder into the core Java source directory pool.
            sourceSet.java.srcDir(
                project.layout.buildDirectory.dir("generated/sources/annotationProcessor/java/${sourceSet.name}")
            )
        }

        // Lazily provision the default processor when modelgenProcessor has no user-declared dependencies
        project.configurations.matching { it.name == 'modelgenProcessor' }.configureEach { config ->
            config.defaultDependencies { deps ->
                String notation = modelgen.processorArtifact.orNull?.trim()
                if (!notation) {
                    notation = resolveDefaultProcessor(project)
                }
                deps.add(project.dependencies.create(notation))
            }
        }

        // Bind compiler arguments to all JavaCompile tasks in a Configuration Cache-safe manner
        project.tasks.withType(JavaCompile).configureEach { compileTask ->
            compileTask.options.compilerArgumentProviders.add(new ModelgenCompilerArgumentProvider(modelgen))
        }
    }

    /**
     * Inspects declared dependencies in {@code jpa}, {@code compileOnly}, {@code compileOnlyApi},
     * and {@code implementation} configurations to resolve the matching Hibernate metamodel
     * processor coordinate (and version when explicitly declared on {@code hibernate-core} /
     * {@code hibernate-entitymanager} without a BOM).
     */
    private static String resolveDefaultProcessor(Project project) {
        List<String> candidateConfigs = ['jpa', 'compileOnly', 'compileOnlyApi', 'implementation']
        return candidateConfigs.findResult(HIBERNATE_6_PROCESSOR) { configName ->
            project.configurations.find { it.name == configName }?.dependencies?.findResult { dep->
                // Hibernate 5.x
                if (dep.group == HIBERNATE_5_GROUP && dep.name in ['hibernate-core', 'hibernate-entitymanager']) {
                    return dep.version ? "${HIBERNATE_5_PROCESSOR}:${dep.version}" : HIBERNATE_5_PROCESSOR
                }

                // Hibernate 6.x / 7.0+
                if (dep.group == HIBERNATE_GROUP && dep.name in ['hibernate-platform', 'hibernate-core']) {
                    // def majorVersion = (dep.version =~ /^(\d+)\./).with { find() ? group(1).toInteger() : 0 }
                    int majorVersion = 0
                    if (dep.version != null) {
                        def matcher = (dep.version =~ /^(\d+)\./)
                        if (matcher.find()) {
                            majorVersion = matcher.group(1).toInteger()
                        }
                    }
                    String baseCoord = (majorVersion >= 7) ? HIBERNATE_7_PROCESSOR : HIBERNATE_6_PROCESSOR

                    // Propagate version only when declared directly on hibernate-core (no BOM)
                    return (dep.name == 'hibernate-core' && dep.version) ? "${baseCoord}:${dep.version}" : baseCoord
                }

                return null
            }
        }
    }

    /**
     * Configuration Cache-safe {@link CommandLineArgumentProvider} translating {@link ModelgenExtension}
     * properties into {@code javac} {@code -A} annotation processor options.
     *
     * @since 1.13.0
     */
    static class ModelgenCompilerArgumentProvider implements CommandLineArgumentProvider {

        @Input
        final Property<Boolean> suppressJakartaData

        @Input
        @Optional
        final Property<Boolean> addGeneratedAnnotation

        @Input
        @Optional
        final Property<Boolean> addGenerationDate

        /**
         * Constructs a new compiler argument provider bound to the given {@link ModelgenExtension}.
         *
         * @param ext The nested modelgen extension holding lazy configuration properties.
         */
        ModelgenCompilerArgumentProvider(ModelgenExtension ext) {
            this.suppressJakartaData = ext.suppressJakartaData
            this.addGeneratedAnnotation = ext.addGeneratedAnnotation
            this.addGenerationDate = ext.addGenerationDate
        }

        @Override
        Iterable<String> asArguments() {
            List<String> args = []
            if (suppressJakartaData.getOrElse(false)) {
                args << '-AsuppressJakartaDataMetamodel=true'
            }
            if (addGeneratedAnnotation.isPresent()) {
                args << "-AaddGeneratedAnnotation=${addGeneratedAnnotation.get()}".toString()
            }
            if (addGenerationDate.isPresent()) {
                args << "-AaddGenerationDate=${addGenerationDate.get()}".toString()
            }
            return args
        }
    }

}
