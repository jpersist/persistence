/*
 * Copyright 2024-2026 JPersist
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package persist.hibernate.gradle.action

import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.Property
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.workers.WorkerExecutor
import persist.hibernate.gradle.worker.EnhancementWorker
import persist.jakarta.gradle.util.JPMSWorkerSupport

import javax.inject.Inject

/**
 * Post-compilation {@link Action} that performs in-place Hibernate bytecode enhancement
 * on compiled classes using a classloader-isolated {@link EnhancementWorker}.
 * <p>
 * This action is attached to the {@code compileJava} task's {@code doLast} hook,
 * modifying compiled classes directly in their output destination directory via Gradle's
 * Worker API before downstream packaging tasks consume them.
 * </p>
 *
 * @since 1.9.2
 * @see EnhancementWorker
 */
abstract class HibernateEnhanceAction implements Action<Task> {

    /**
     * The active JPA specification version string driving enhancement engine selection.
     *
     * @return The lazy property holding the JPA version string.
     */
    abstract Property<String> getJpaVersion()

    /**
     * Toggles Hibernate lazy initialization enhancement at the bytecode level.
     *
     * @return The lazy property controlling lazy initialization enhancement.
     */
    abstract Property<Boolean> getLazyInitializationEnabled()

    /**
     * Toggles Hibernate inline dirty tracking bytecode enhancement.
     *
     * @return The lazy property controlling dirty tracking enhancement.
     */
    abstract Property<Boolean> getDirtyTrackingEnabled()

    /**
     * Toggles Hibernate bidirectional association management enhancement.
     *
     * @return The lazy property controlling association management enhancement.
     */
    abstract Property<Boolean> getAssociationManagementEnabled()

    /**
     * Toggles extended bytecode enhancement for non-entity utility classes.
     *
     * @return The lazy property controlling extended enhancement.
     */
    abstract Property<Boolean> getExtendedEnhancementEnabled()

    /**
     * Classpath containing Hibernate bytecode enhancer engine binaries and persistence tools.
     *
     * @return The configurable file collection for the enhancer classpath.
     */
    abstract ConfigurableFileCollection getEnhanceClasspath()

    /**
     * Compilation classpath of the module, required for resolving entity type hierarchies.
     *
     * @return The configurable file collection for the compile classpath.
     */
    abstract ConfigurableFileCollection getCompileClasspath()

    /**
     * Injected Gradle worker executor used to dispatch isolated enhancement work.
     *
     * @return The injected worker executor.
     */
    @Inject
    abstract WorkerExecutor getWorkerExecutor()

    /**
     * Executes in-place Hibernate bytecode enhancement on the compiled classes directory
     * produced by the given {@link JavaCompile} task.
     *
     * @param task The {@link JavaCompile} task whose compiled classes are to be enhanced.
     */
    @Override
    void execute(Task task) {
        JavaCompile compileTask = (JavaCompile) task
        File classesFolder = compileTask.destinationDirectory.get().asFile

        if (!classesFolder.exists()) {
            return
        }

        def version = jpaVersion.get()
        def enableLazyInitialization = lazyInitializationEnabled.getOrElse(false)
        def enableDirtyTracking = dirtyTrackingEnabled.getOrElse(false)
        def enableAssociationManagement = associationManagementEnabled.getOrElse(false)
        def enableExtendedEnhancement = extendedEnhancementEnabled.getOrElse(false)

        def toolsetFiles = enhanceClasspath.getFiles()
        def externalDependencies = compileClasspath.getFiles()

        Set<File> allModularFiles = new LinkedHashSet<>(toolsetFiles)
        allModularFiles.addAll(externalDependencies)

        def workQueue = JPMSWorkerSupport.createWorkQueue(
            workerExecutor,
            EnhancementWorker,
            version,
            classesFolder,
            allModularFiles
        )

        workQueue.submit(EnhancementWorker) { params ->
            params.jpaVersion.set(version)
            params.compiledClassesDir.set(classesFolder)
            params.enhancedClassesDir.set(classesFolder)
            params.compileClasspath.from(externalDependencies)
            params.lazyInitializationEnabled.set(enableLazyInitialization)
            params.dirtyTrackingEnabled.set(enableDirtyTracking)
            params.associationManagementEnabled.set(enableAssociationManagement)
            params.extendedEnhancementEnabled.set(enableExtendedEnhancement)
        }

        // Wait for worker completion before compileJava finishes so downstream tasks see enhanced bytecode
        workQueue.await()
    }

}
