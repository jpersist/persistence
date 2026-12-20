package persist.hibernate.gradle.plugin

import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPlugin
import org.gradle.api.tasks.CompileClasspathNormalizer
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.compile.JavaCompile
import persist.hibernate.gradle.action.HibernateEnhanceAction
import persist.hibernate.gradle.extension.HibernateExtension
import persist.hibernate.gradle.task.HibernateEnhancementTask
import persist.jakarta.gradle.extension.PersistenceExtension
import persist.jakarta.gradle.plugin.JakartaPersistencePlugin

/**
 * Main entry point for the Hibernate Bytecode Enhancement Plugin.
 * <p>
 * This plugin applies the {@link org.gradle.api.plugins.JavaPlugin}, registers a customizable
 * <code>hibernate</code> configuration extension block, and attaches an in-place
 * {@link HibernateEnhanceAction} to {@code compileJava.doLast} for every active project source set layout whose
 * {@code java.srcDirs} contain at least one directory that physically exists on disk.
 * </p>
 * <p>
 * <b>Since 1.7.0:</b> Enhancement is only registered for source sets that have
 * at least one physical Java source directory present on disk. Source sets with no existing
 * {@code java.srcDirs} directories are silently skipped, preventing clean IDE workspaces
 * from being cluttered with empty configurations.
 * </p>
 * <p>
 * <b>Since 1.8.0:</b> Bytecode transformation is delegated to an
 * isolated {@link persist.hibernate.gradle.worker.EnhancementWorker} submitted via
 * {@link org.gradle.workers.WorkerExecutor}.
 * The plugin resolves the active JPA specification version from the
 * {@link PersistenceExtension} registered by the
 * {@link JakartaPersistencePlugin} and dynamically selects the correct
 * Persistence Tools provider library ({@code persistence-tools-jakarta} or
 * {@code persistence-tools-legacy}) into a per-source-set isolated classpath
 * configuration. This decouples enhancement from direct Hibernate API
 * imports and ensures the Gradle daemon's classpath remains unpolluted.
 * </p>
 * <p>
 * <b>Since 1.9.2:</b> The standalone {@link HibernateEnhancementTask} is deprecated and replaced by
 * {@link HibernateEnhanceAction}, which executes directly as a {@code doLast} action on the
 * {@link JavaCompile} task. Enhancement settings, version providers, and toolset classpaths are
 * registered as inputs on {@link JavaCompile} for reliable incremental build tracking and caching.
 * </p>
 *
 * @see HibernateExtension
 * @see HibernateEnhanceAction
 * @see persist.hibernate.gradle.worker.EnhancementWorker
 */
class HibernateEnhancementPlugin implements Plugin<Project> {

    /**
     * Applies the Hibernate bytecode enhancement configuration to the target project.
     * <p>
     * Registers the {@code hibernate} extension, resolves the active JPA specification
     * version from the {@link PersistenceExtension}, creates per-source-set isolated
     * classpath configurations carrying the correct Persistence Tools provider, registers
     * {@link HibernateEnhanceAction} instances attached to {@code compileJava.doLast},
     * and registers enhancement inputs on the compilation tasks.
     * </p>
     *
     * @param project The target Gradle project.
     */
    @Override
    void apply(Project project) {
        project.plugins.apply(JavaPlugin)

        def hibernate = JakartaPersistencePlugin.findOrCreateExtension(project, 'hibernate', HibernateExtension)

        hibernate.enhancement { enhancement ->
            enhancement.enableLazyInitialization.convention(true)
            enhancement.enableDirtyTracking.convention(true)
            enhancement.enableAssociationManagement.convention(true)
            enhancement.enableExtendedEnhancement.convention(false)
        }

        project.extensions.getByType(SourceSetContainer).configureEach { sourceSet ->
            // We strictly check for Java source directories since this is a bytecode enhancer
            boolean hasJavaSources = sourceSet.java.srcDirs.any { it.exists() }

            if (hasJavaSources) {
                // Dynamic task naming based on the source set context (e.g., main -> compileJava)
                def compileTaskName = sourceSet.compileJavaTaskName
                def enhancement = hibernate.enhancement

                // Fetch the compilation task lazily using provider mappings to prevent premature instantiation
                def compileTaskProvider = project.tasks.named(compileTaskName, JavaCompile)

                // Locate the active root JPA extension instance to inherit the specification version string
                def extensionContainer = project.extensions.findByName('persistence')
                def activeVersionProvider = project.providers.provider {
                    if (extensionContainer instanceof NamedDomainObjectContainer) {
                        def persistenceExtension = extensionContainer.maybeCreate(sourceSet.name)
                        if (persistenceExtension instanceof PersistenceExtension) {
                            return persistenceExtension.version.getOrElse("3.0")
                        }
                    }
                    return "3.0" // Default fallback standard
                }

                // Register an isolated internal configuration container for this source set's execution tools
                def enhanceConfigName = sourceSet.name == 'main' ? "hibernateEnhanceClasspath" : "${sourceSet.name}HibernateEnhanceClasspath"
                def enhanceConfigProvider = project.configurations.register(enhanceConfigName) { config ->
                    config.canBeConsumed = false
                    config.canBeResolved = true

                    // Wire version constraints and coordinates dynamically at configuration time
                    config.extendsFrom(project.configurations.named(sourceSet.compileClasspathConfigurationName).get())
                }

                def persistenceToolsFilesProvider = activeVersionProvider.map { jpaVersion ->
                    JakartaPersistencePlugin.resolvePersistenceToolsFiles(project, jpaVersion)
                }

                def enhanceAction = project.objects.newInstance(HibernateEnhanceAction)
                enhanceAction.jpaVersion.set(activeVersionProvider)
                enhanceAction.enhanceClasspath.from(enhanceConfigProvider)
                enhanceAction.enhanceClasspath.from(persistenceToolsFilesProvider)
                enhanceAction.compileClasspath.from(sourceSet.compileClasspath)
                enhanceAction.lazyInitializationEnabled.set(enhancement.enableLazyInitialization)
                enhanceAction.dirtyTrackingEnabled.set(enhancement.enableDirtyTracking)
                enhanceAction.associationManagementEnabled.set(enhancement.enableAssociationManagement)
                enhanceAction.extendedEnhancementEnabled.set(enhancement.enableExtendedEnhancement)

                compileTaskProvider.configure { compileTask ->
                    // Register enhancement settings & toolset classpath on compileJava for accurate caching
                    compileTask.inputs.property("hibernateJpaVersion", activeVersionProvider)
                    compileTask.inputs.property("hibernateLazyInitialization", enhancement.enableLazyInitialization)
                    compileTask.inputs.property("hibernateDirtyTracking", enhancement.enableDirtyTracking)
                    compileTask.inputs.property("hibernateAssociationManagement", enhancement.enableAssociationManagement)
                    compileTask.inputs.property("hibernateExtendedEnhancement", enhancement.enableExtendedEnhancement)
                    compileTask.inputs.files(enhanceConfigProvider)
                        .withNormalizer(CompileClasspathNormalizer)
                        .withPropertyName("hibernateEnhanceClasspath")
                    compileTask.inputs.files(persistenceToolsFilesProvider)
                        .withNormalizer(CompileClasspathNormalizer)
                        .withPropertyName("hibernatePersistenceToolsClasspath")

                    compileTask.doLast("hibernateEnhance", enhanceAction)
                }
            }
        }
    }

}
