package persist.openjpa.gradle.plugin

import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.process.CommandLineArgumentProvider
import persist.openjpa.gradle.extension.MetaModelExtension
import persist.openjpa.gradle.extension.OpenJPAExtension

import javax.inject.Inject

/**
 * Gradle plugin that configures the OpenJPA annotation processor for static canonical
 * metamodel class generation.
 * <p>
 * This plugin idempotently registers the {@code openjpa} extension container, wires per-source-set
 * compiler arguments derived from {@link persist.openjpa.gradle.extension.MetaModelExtension}
 * into each source set's {@code compileJava} task via {@link CommandLineArgumentProvider}, and
 * exposes generated annotation processor source directories for seamless IDE indexing.
 * </p>
 * <p>
 * The plugin also provisions the default {@code org.apache.openjpa:openjpa} dependency on the
 * unified {@code modelgenProcessor} configuration via {@code defaultDependencies} when no
 * explicit dependency or {@code processorArtifact} override has been declared.
 * </p>
 * <p>
 * <b>Since 1.13.0:</b> Replaces {@code afterEvaluate} with Configuration Cache-safe
 * {@code defaultDependencies} on {@code modelgenProcessor}, automatically propagates the version
 * declared on OpenJPA dependencies ({@code openjpa}, {@code openjpa-persistence}, or
 * {@code openjpa-kernel}) when no BOM is used, supports overriding via
 * {@code openjpa.<sourceSet>.metamodel.processorArtifact}, and binds compiler arguments lazily
 * via {@link OpenJPAMetaModelGenerationPlugin.OpenJPACompilerArgumentProvider} so DSL overrides
 * execute at task execution time.
 * </p>
 *
 * @see OpenJPAExtension
 * @see MetaModelExtension
 * @since 1.8.0
 */
class OpenJPAMetaModelGenerationPlugin implements Plugin<Project> {

    private static final String OPENJPA_GROUP = 'org.apache.openjpa'
    private static final String OPENJPA_PROCESSOR = 'org.apache.openjpa:openjpa'
    private static final List<String> OPENJPA_ARTIFACTS = ['openjpa', 'openjpa-persistence', 'openjpa-kernel']

    /**
     * Applies the OpenJPA metamodel annotation processor configuration to the target project.
     * <p>
     * Registers the {@code openjpa} extension container (if not already present),
     * wires per-source-set compiler arguments derived from
     * {@link persist.openjpa.gradle.extension.MetaModelExtension}, and provisions the
     * default {@code org.apache.openjpa:openjpa} dependency on the
     * {@code modelgenProcessor} configuration when no user override is present.
     * </p>
     *
     * @param project The target Gradle project.
     */
    @Override
    void apply(Project project) {
        project.plugins.apply(JavaPlugin)

        def container = project.extensions.findByName('openjpa') as NamedDomainObjectContainer<OpenJPAExtension>
        if (container == null) {
            container = project.objects.domainObjectContainer(OpenJPAExtension)
            project.extensions.add('openjpa', container)
        }

        project.extensions.getByType(SourceSetContainer).configureEach { sourceSet ->
            def extension = container.maybeCreate(sourceSet.name)

            def compilerArgumentProvider = project.objects.newInstance(OpenJPACompilerArgumentProvider, extension.metaModel)

            // Expose annotation processor output directory to the IDE compiler paths
            sourceSet.java.srcDir(
                project.layout.buildDirectory.dir("generated/sources/annotationProcessor/${sourceSet.java.name}/${sourceSet.name}")
            )

            project.tasks.named(sourceSet.compileJavaTaskName, JavaCompile) { compileTask ->
                compileTask.options.compilerArgumentProviders.add(compilerArgumentProvider)
            }
        }

        // Lazily provision the default processor when modelgenProcessor has no user-declared dependencies
        project.configurations.matching { it.name == 'modelgenProcessor' }.configureEach { config ->
            config.defaultDependencies { deps ->
                String notation = container.find { it.name == 'main' }?.metaModel?.processorArtifact?.orNull?.trim()
                if (!notation) {
                    notation = resolveDefaultProcessor(project)
                }
                deps.add(project.dependencies.create(notation))
            }
        }
    }

    /**
     * Inspects declared dependencies in {@code jpa}, {@code compileOnly}, {@code compileOnlyApi},
     * and {@code implementation} configurations to resolve the OpenJPA metamodel processor
     * coordinate, propagating the declared version from {@code openjpa}, {@code openjpa-persistence},
     * or {@code openjpa-kernel} when present.
     *
     * @param project The target Gradle project.
     * @return The resolved Maven coordinate notation for the OpenJPA annotation processor
     *         (with {@code :<version>} appended when declared on a matching dependency).
     */
    private static String resolveDefaultProcessor(Project project) {
        List<String> candidateConfigs = ['jpa', 'compileOnly', 'compileOnlyApi', 'implementation']
        return candidateConfigs.findResult(OPENJPA_PROCESSOR) { configName ->
            project.configurations.find { it.name == configName }?.dependencies?.findResult { dep ->
                if (dep.group == OPENJPA_GROUP && dep.name in OPENJPA_ARTIFACTS) {
                    return dep.version ? "${OPENJPA_PROCESSOR}:${dep.version}".toString() : OPENJPA_PROCESSOR
                }
                return null
            }
        }
    }

    /**
     * Configuration Cache-safe {@link CommandLineArgumentProvider} translating {@link MetaModelExtension}
     * properties into {@code javac} {@code -Aopenjpa.*} annotation processor options.
     *
     * @since 1.13.0
     */
    static class OpenJPACompilerArgumentProvider implements CommandLineArgumentProvider {

        /**
         * Nested OpenJPA metamodel extension tracked lazily as a task input hierarchy.
         */
        @Nested
        final MetaModelExtension metaModel

        /**
         * Constructs a new compiler argument provider bound to the given {@link MetaModelExtension}.
         *
         * @param metaModel The nested metamodel extension holding lazy configuration properties.
         */
        @Inject
        OpenJPACompilerArgumentProvider(MetaModelExtension metaModel) {
            this.metaModel = metaModel
        }

        /**
         * Evaluates configured {@link MetaModelExtension} properties and formats them into
         * {@code -Aopenjpa.*} {@code javac} compiler arguments.
         *
         * @return An iterable of formatted annotation processor arguments.
         */
        @Override
        Iterable<String> asArguments() {
            List<String> args = []
            metaModel.enabled.orNull?.with { value -> args.add("-Aopenjpa.metamodel=${value}") }
            metaModel.logLevel.orNull?.with { value -> args.add("-Aopenjpa.log=${value}") }
            metaModel.source.orNull?.with { value -> args.add("-Aopenjpa.source=${value}") }
            metaModel.naming.orNull?.with { value -> args.add("-Aopenjpa.naming=${value}") }
            metaModel.header.orNull?.with { value -> args.add("-Aopenjpa.header=${value}") }
            metaModel.addGeneratedAnnotation.orNull?.with { value -> args.add("-Aopenjpa.addGeneratedAnnotation=${value}") }
            return args
        }
    }

}
