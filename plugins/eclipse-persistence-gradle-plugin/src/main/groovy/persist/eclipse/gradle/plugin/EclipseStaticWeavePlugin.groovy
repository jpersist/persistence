package persist.eclipse.gradle.plugin

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.tasks.ClasspathNormalizer
import org.gradle.api.tasks.CompileClasspathNormalizer
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.language.jvm.tasks.ProcessResources
import persist.eclipse.gradle.action.EclipseWeaveAction
import persist.eclipse.gradle.task.EclipseWeaveTask

/**
 * Main entry point for the EclipseLink Static Weaving Plugin.
 * <p>
 * This plugin applies the {@link org.gradle.api.plugins.JavaPlugin} and registers a high-performance,
 * incremental bytecode modification task for every discovered source set whose
 * {@code java.srcDirs} contain at least one directory that physically exists on disk.
 * It programmatically triggers EclipseLink's <code>StaticWeave</code> execution framework
 * post-compilation, transforming standard JPA entities in-place within the compilation pipeline
 * output boundaries. When the {@code jpa} configuration is present (e.g.&nbsp;via
 * {@link persist.jakarta.gradle.plugin.JakartaPersistencePlugin}), the {@code weave} configuration
 * lazily extends from it to inherit platform version constraints.
 * </p>
 * <p>
 * This enables performance optimizations such as strict lazy loading, fetch graph mechanics,
 * and advanced inline dirty tracking without requiring an active <code>-javaagent</code> JVM argument at runtime.
 * </p>
 * <p>
 * <b>Since 1.5.1:</b> The weaving task is automatically skipped if no
 * {@code META-INF/persistence.xml} is found in the processed resources output directory,
 * preventing unnecessary failures in modules that do not define a persistence unit.
 * Additionally, the plugin now resolves a source-set-specific {@code jarFile} configuration
 * (e.g.&nbsp;{@code jarFile} for {@code main}, {@code testJarFile} for {@code test}) and feeds
 * it to the {@link EclipseWeaveTask#getJarFileClasspath() jarFileClasspath}, enabling correct
 * resolution of {@code <jar-file>} entries in multi-module projects.
 * </p>
 *
 * <p>
 * <b>Since 1.5.4:</b> The default {@code org.eclipse.persistence.jpa} weave dependency
 * is now added conditionally — only when the user has not declared any custom dependencies
 * in the {@code weave} configuration. This allows projects to substitute or override
 * the default weave dependency without conflicts.
 * </p>
 *
 * <p>
 * <b>Since 1.7.0:</b> The plugin now registers a source-set-specific internal
 * {@code weavingClasspath} configuration (e.g.&nbsp;{@code weavingClasspath} for {@code main},
 * {@code testWeavingClasspath} for {@code test}) with {@code canBeConsumed = false} and
 * {@code canBeResolved = true}. This configuration lazily extends from the global user-facing
 * {@code weave} configuration, isolating the weaving task execution graph. The
 * {@link EclipseWeaveTask} now reads its {@code weaveClasspath} directly from this isolated
 * internal configuration provider, protecting task property resolution states and maintaining
 * full compatibility with the Gradle Configuration Cache. The weaving task is only registered
 * for source sets that have at least one physical Java source directory present on disk.
 * Source sets with no existing {@code java.srcDirs} directories are silently skipped,
 * preventing clean IDE workspaces from being cluttered with empty tasks
 * (e.g.&nbsp;{@code eclipseWeaveTestClasses}).
 * </p>
 *
 * @see EclipseWeaveTask
 */
class EclipseStaticWeavePlugin implements Plugin<Project> {

    /**
     * Applies the EclipseLink static weaving configuration to the target project.
     * <p>
     * Creates the {@code weave} configuration, registers per-source-set
     * {@link EclipseWeaveTask} instances with isolated classpath resolution, hooks
     * the weave task into the build lifecycle, and provisions the default
     * {@code org.eclipse.persistence.jpa} dependency when no user override is present.
     * </p>
     *
     * @param project The target Gradle project.
     */
    @Override
    void apply(Project project) {
        project.plugins.apply(JavaPlugin)

        def weaveConfig = project.configurations.maybeCreate('weave')
        project.configurations.matching { it.name == 'jpa'}.configureEach { jpaConfig ->
            weaveConfig.extendsFrom(jpaConfig)
        }

        project.extensions.getByType(SourceSetContainer).configureEach { sourceSet ->
            // Weaving requires both entity classes and an active persistence.xml context file
            boolean hasSources = sourceSet.java.srcDirs.any { it.exists() }

            if (hasSources) {
                // Dynamic task naming based on the source set context (e.g., main -> compileJava)
                String classesTaskName = sourceSet.getClassesTaskName()
                String compileTaskName = sourceSet.getCompileJavaTaskName()
                String weaveTaskName = "eclipseWeave${classesTaskName.capitalize()}"

                def objects = project.objects

                def jarFileConfigName = sourceSet.name == 'main' ? "jarFile" : "${sourceSet.name}JarFile"

                // Instantiate source-set-specific internal weaving classpaths
                def weavingClasspathName = sourceSet.name == 'main' ? "weavingClasspath" : "${sourceSet.name}WeavingClasspath"
                def weavingClasspathProvider = project.configurations.register(weavingClasspathName) { config ->
                    config.canBeConsumed = false
                    config.canBeResolved = true
                    // Extends from the global user-facing 'weave' configuration container
                    config.extendsFrom(weaveConfig)
                }

                // Fetch the compileJava task provider safely
                def compileJavaProvider = project.tasks.named(compileTaskName, JavaCompile)

                // Locate the native, built-in processResources task provider
                def processResourcesProvider = project.tasks.named(sourceSet.processResourcesTaskName, ProcessResources)
                def processResourcesDestinationDir = processResourcesProvider.flatMap { task ->
                    objects.directoryProperty().fileValue(task.destinationDir)
                }

                def weaveAction = objects.newInstance(EclipseWeaveAction)
                weaveAction.resourcesDir.set(processResourcesDestinationDir)
                weaveAction.jarFileClasspath.from(project.configurations.matching { it.name == jarFileConfigName })
                weaveAction.weaveClasspath.from(weavingClasspathProvider)
                weaveAction.compileClasspath.from(sourceSet.compileClasspath)

                compileJavaProvider.configure { compileTask ->
                    // Ensure persistence.xml is generated and copied before compileJava runs
                    compileTask.dependsOn(processResourcesProvider)

                    // Register weaving inputs on compileJava so up-to-date & build cache invalidate if persistence.xml or weaveClasspath changes
                    compileTask.inputs.files(processResourcesDestinationDir)
                        .withPathSensitivity(PathSensitivity.RELATIVE)
                        .withPropertyName("eclipseWeaveResourcesDir")
                    compileTask.inputs.files(weavingClasspathProvider)
                        .withNormalizer(CompileClasspathNormalizer)
                        .withPropertyName("eclipseWeaveClasspath")
                    compileTask.inputs.files(project.configurations.matching { it.name == jarFileConfigName })
                        .withNormalizer(ClasspathNormalizer)
                        .withPropertyName("eclipseWeaveJarFileClasspath")

                    compileTask.doLast("eclipseWeave", weaveAction)
                }
            }
        }

        project.afterEvaluate {
            def weaveConfigName = 'weave'
            project.configurations.named(weaveConfigName).configure { config ->
                if (config.dependencies.isEmpty()) {
                    project.dependencies.add(weaveConfigName, 'org.eclipse.persistence:org.eclipse.persistence.jpa')
                }
            }
        }
    }

}
