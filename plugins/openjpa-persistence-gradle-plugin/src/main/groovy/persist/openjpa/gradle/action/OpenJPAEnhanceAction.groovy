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
 * <p>
 * This action is attached to the {@code compileJava} task's {@code doLast} hook,
 * modifying compiled classes directly in their output directory by executing
 * {@code org.apache.openjpa.enhance.PCEnhancer} via {@link ExecOperations}.
 * </p>
 *
 * @since 1.9.2
 */
abstract class OpenJPAEnhanceAction implements Action<Task> {

    /**
     * Toggles whether the enhancer should add a default no-argument constructor
     * to entity classes that lack one.
     *
     * @return The lazy property controlling default constructor generation.
     */
    abstract Property<Boolean> getAddDefaultConstructor()

    /**
     * Toggles whether the enhancer should enforce property access restrictions
     * on persistent entity fields.
     *
     * @return The lazy property controlling property restriction enforcement.
     */
    abstract Property<Boolean> getEnforcePropertyRestrictions()

    /**
     * The processed resources directory containing {@code META-INF/persistence.xml}.
     *
     * @return The lazy directory property tracking the processed resources directory.
     */
    abstract DirectoryProperty getResourcesDir()

    /**
     * The runtime classpath carrying OpenJPA core toolset binaries.
     *
     * @return The file collection managing the OpenJPA enhancer toolset dependencies.
     */
    abstract ConfigurableFileCollection getEnhancerClasspath()

    /**
     * The complete compile dependencies of the module, required by OpenJPA to inspect relationship types.
     *
     * @return The file collection managing the project's compilation dependencies.
     */
    abstract ConfigurableFileCollection getCompileClasspath()

    /**
     * Injected Gradle object factory for creating file collections.
     *
     * @return The injected object factory.
     */
    @Inject
    abstract ObjectFactory getObjectFactory()

    /**
     * Injected Gradle execution operations service for launching the OpenJPA enhancer JVM process.
     *
     * @return The injected execution operations service.
     */
    @Inject
    abstract ExecOperations getExecOperations()

    /**
     * Executes the OpenJPA bytecode enhancement process on the compiled classes directory
     * produced by the given {@link JavaCompile} task.
     * <p>
     * Assembles the execution classpath (enhancer classpath, compile classpath, compiled classes,
     * and processed resources) and forks OpenJPA's {@code PCEnhancer} tool in an isolated JVM process.
     * </p>
     *
     * @param task The {@link JavaCompile} task whose compiled classes are to be enhanced.
     */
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
