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
 *
 * @since 1.9.2
 * @see EnhancementWorker
 */
abstract class HibernateEnhanceAction implements Action<Task> {

    abstract Property<String> getJpaVersion()
    abstract Property<Boolean> getLazyInitializationEnabled()
    abstract Property<Boolean> getDirtyTrackingEnabled()
    abstract Property<Boolean> getAssociationManagementEnabled()
    abstract Property<Boolean> getExtendedEnhancementEnabled()

    abstract ConfigurableFileCollection getEnhanceClasspath()
    abstract ConfigurableFileCollection getCompileClasspath()

    @Inject
    abstract WorkerExecutor getWorkerExecutor()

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
