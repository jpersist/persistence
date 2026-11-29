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

package persist.openjpa.gradle.action

import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.process.ExecOperations

import javax.inject.Inject

/**
 * Post-compilation {@link Action} that performs in-place bytecode enhancement
 * for Apache OpenJPA entities using OpenJPA's {@code PCEnhancer} tool.
 *
 * @since 1.9.2
 */
abstract class OpenJPAEnhanceAction implements Action<Task> {

    abstract Property<Boolean> getAddDefaultConstructor()
    abstract Property<Boolean> getEnforcePropertyRestrictions()
    abstract DirectoryProperty getResourcesDir()
    abstract ConfigurableFileCollection getEnhancerClasspath()
    abstract ConfigurableFileCollection getCompileClasspath()

    @Inject
    abstract ObjectFactory getObjectFactory()

    @Inject
    abstract ExecOperations getExecOperations()

    @Override
    void execute(Task task) {
        JavaCompile compileTask = (JavaCompile) task
        File classesFolder = compileTask.destinationDirectory.get().asFile
        File resourcesFolder = resourcesDir.get().asFile

        if (!classesFolder.exists() || !resourcesFolder.exists()) {
            return
        }

        File pXmlFile = new File(resourcesFolder, "META-INF/persistence.xml")
        if (!pXmlFile.exists()) {
            return
        }

        boolean epr = enforcePropertyRestrictions.getOrElse(false)
        boolean adc = addDefaultConstructor.getOrElse(true)

        def executionClasspath = objectFactory.fileCollection().from(
            enhancerClasspath,
            compileClasspath,
            classesFolder,
            resourcesFolder
        )

        execOperations.javaexec { spec ->
            spec.mainClass.set('org.apache.openjpa.enhance.PCEnhancer')
            spec.classpath = executionClasspath
            spec.args(
                '-directory', classesFolder.absolutePath,
                '-addDefaultConstructor', adc,
                '-enforcePropertyRestrictions', epr
            )
        }
    }

}
