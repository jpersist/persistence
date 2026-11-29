package persist.openjpa.gradle.plugin

import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.tasks.CompileClasspathNormalizer
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.language.jvm.tasks.ProcessResources
import persist.openjpa.gradle.action.OpenJPAEnhanceAction
import persist.openjpa.gradle.extension.OpenJPAExtension
import persist.openjpa.gradle.task.OpenJPAEnhanceTask

/**
 * Gradle plugin that performs compile-time bytecode enhancement for OpenJPA entity classes.
 * <p>
 * This plugin attaches an in-place {@link OpenJPAEnhanceAction} to {@code compileJava.doLast}
 * that forks an isolated JVM process running the OpenJPA {@code PCEnhancer} tool.
 * Enhanced entity classes gain persistence capability hooks injected directly into the
 * compiled binaries, enabling transparent state management and dirty tracking without
 * runtime proxies or a {@code -javaagent}.
 * </p>
 * <p>
 * The plugin automatically creates an {@code enhancement} dependency configuration, sets up
 * isolated classpath resolution per source set, and registers enhancement inputs on the
 * compilation task for reliable incremental build tracking and build caching.
 * </p>
 * <p>
 * <b>Since 1.9.2:</b> The standalone {@link OpenJPAEnhanceTask} is deprecated and replaced by
 * {@link OpenJPAEnhanceAction}, which executes directly as a {@code doLast} action on the
 * {@link JavaCompile} task. Compilation is configured to depend on {@code processResources}.
 * </p>
 *
 * @since 1.8.0
 * @see OpenJPAEnhanceAction
 * @see OpenJPAEnhanceTask
 */
class OpenJPAEnhancementPlugin implements Plugin<Project> {

    /**
     * Applies the OpenJPA bytecode enhancement configuration to the target project.
     * <p>
     * Registers the {@code openjpa} extension container (if not already present),
     * creates per-source-set isolated classpath configurations, registers
     * {@link OpenJPAEnhanceAction} instances attached to {@code compileJava.doLast},
     * registers enhancement inputs on the compilation tasks, and provisions the default
     * {@code org.apache.openjpa:openjpa} dependency when no user override is present.
     * </p>
     *
     * @param project The target Gradle project.
     */
    @Override
    void apply(Project project) {
        project.plugins.apply(JavaPlugin)

        NamedDomainObjectContainer<OpenJPAExtension> container = project.extensions.findByName('openjpa') as NamedDomainObjectContainer<OpenJPAExtension>
        if (container == null) {
            container = project.objects.domainObjectContainer(OpenJPAExtension)
            project.extensions.add('openjpa', container)
        }

        def enhancementConfig = project.configurations.maybeCreate('enhancement')
        project.configurations.matching { it.name == 'jpa'}.configureEach { jpaConfig ->
            enhancementConfig.extendsFrom(jpaConfig)
        }

        project.extensions.getByType(SourceSetContainer).configureEach { sourceSet ->
            // Enhancement requires both entity classes and an active persistence.xml context file
            boolean hasSources = sourceSet.java.srcDirs.any { it.exists() }

            if (hasSources) {
                def extension = container.maybeCreate(sourceSet.name)

                // Dynamic task naming based on the source set context (e.g., main -> compileJava)
                def compileTaskName = sourceSet.compileJavaTaskName

                def objects = project.objects

                // Instantiate source-set-specific internal enhancement classpaths
                def enhancementClasspathName = sourceSet.name == 'main' ? "enhancementClasspath" : "${sourceSet.name}EnhancementClasspath"
                def enhancementClasspathProvider = project.configurations.register(enhancementClasspathName) { config ->
                    config.canBeConsumed = false
                    config.canBeResolved = true
                    // Extends from the global user-facing 'enhancement' configuration container
                    config.extendsFrom(enhancementConfig)
                }

                // Fetch the compileJava task provider safely
                def compileJavaProvider = project.tasks.named(compileTaskName, JavaCompile)

                // Locate the native, built-in processResources task provider
                def processResourcesProvider = project.tasks.named(sourceSet.processResourcesTaskName, ProcessResources)
                def processResourcesDestinationDir = processResourcesProvider.flatMap { task ->
                    objects.directoryProperty().fileValue(task.destinationDir)
                }

                def enhanceAction = objects.newInstance(OpenJPAEnhanceAction)
                enhanceAction.resourcesDir.set(processResourcesDestinationDir)
                enhanceAction.enhancerClasspath.from(enhancementClasspathProvider)
                enhanceAction.compileClasspath.from(sourceSet.compileClasspath)
                enhanceAction.addDefaultConstructor.set(extension.enhancement.addDefaultConstructor)
                enhanceAction.enforcePropertyRestrictions.set(extension.enhancement.enforcePropertyRestrictions)

                compileJavaProvider.configure { compileTask ->
                    // Ensure persistence.xml is generated and copied before compileJava runs
                    compileTask.dependsOn(processResourcesProvider)

                    // Register enhancement settings, resources, and toolset classpath on compileJava for caching
                    compileTask.inputs.property("openjpaAddDefaultConstructor", extension.enhancement.addDefaultConstructor)
                    compileTask.inputs.property("openjpaEnforcePropertyRestrictions", extension.enhancement.enforcePropertyRestrictions)
                    compileTask.inputs.files(processResourcesDestinationDir)
                        .withPathSensitivity(PathSensitivity.RELATIVE)
                        .withPropertyName("openjpaResourcesDir")
                    compileTask.inputs.files(enhancementClasspathProvider)
                        .withNormalizer(CompileClasspathNormalizer)
                        .withPropertyName("openjpaEnhancerClasspath")

                    compileTask.doLast("openjpaEnhance", enhanceAction)
                }
            }
        }

        project.afterEvaluate {
            def enhancementConfigName = 'enhancement'
            project.configurations.named(enhancementConfigName).configure { config ->
                if (config.dependencies.isEmpty()) {
                    project.dependencies.add(enhancementConfigName, 'org.apache.openjpa:openjpa')
                }
            }
        }
    }

}
