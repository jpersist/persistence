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

package persist.eclipse.gradle.action

import groovy.xml.XmlParser
import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.logging.Logger
import org.gradle.api.logging.Logging
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.process.ExecOperations
import org.gradle.api.file.FileSystemOperations

import javax.inject.Inject
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Post-compilation {@link Action} that performs in-place static bytecode weaving
 * for EclipseLink entities by executing EclipseLink's {@code StaticWeave} tool
 * in an isolated JVM process.
 * <p>
 * This action is attached to the {@code compileJava} task's {@code doLast} hook,
 * modifying compiled classes directly in their output directory. It stages
 * {@code persistence.xml} and referenced {@code <jar-file>} dependencies into a
 * temporary sandbox directory before invoking {@code StaticWeave}.
 * </p>
 *
 * @since 1.9.2
 */
abstract class EclipseWeaveAction implements Action<Task> {

    private static final Logger LOGGER = Logging.getLogger(EclipseWeaveAction)

    /**
     * The processed resources directory containing {@code META-INF/persistence.xml}.
     *
     * @return The directory property tracking processed resources.
     */
    abstract DirectoryProperty getResourcesDir()

    /**
     * The classpath collection containing EclipseLink tools and runtime binaries
     * required to execute the {@code StaticWeave} main class.
     *
     * @return The file collection managing the weaver runtime binaries.
     */
    abstract ConfigurableFileCollection getWeaveClasspath()

    /**
     * The compilation classpath containing domain classes and third-party dependencies
     * required by EclipseLink for relationship and mapping analysis.
     *
     * @return The file collection managing the project's compilation dependencies.
     */
    abstract ConfigurableFileCollection getCompileClasspath()

    /**
     * The collection of resolved JAR file dependencies declared via {@code <jar-file>}
     * entries in the {@code persistence.xml} descriptor.
     *
     * @return The file collection managing additional jar file dependencies.
     */
    abstract ConfigurableFileCollection getJarFileClasspath()

    /**
     * Injected Gradle file system operations service for staging and cleanup.
     *
     * @return The injected file system operations service.
     */
    @Inject
    abstract FileSystemOperations getFileSystemOperations()

    /**
     * Injected Gradle execution operations service for launching the JVM process.
     *
     * @return The injected execution operations service.
     */
    @Inject
    abstract ExecOperations getExecOperations()

    /**
     * Executes in-place static bytecode weaving on the compiled classes output directory
     * of the given {@link JavaCompile} task.
     * <p>
     * Stages the {@code persistence.xml} and matching {@code <jar-file>} dependencies into a
     * temporary sandbox directory inside the compile task's temporary directory, then forks
     * an isolated JVM process running {@code org.eclipse.persistence.tools.weaving.jpa.StaticWeave}.
     * </p>
     *
     * @param task The {@link JavaCompile} task whose output classes are to be woven.
     */
    @Override
    void execute(Task task) {
        JavaCompile compileTask = (JavaCompile) task
        File classesFolder = compileTask.destinationDirectory.get().asFile
        File resourcesFolder = resourcesDir.get().asFile

        if (!classesFolder.exists() || !resourcesFolder.exists()) {
            return
        }

        File pXmlSource = new File(resourcesFolder, "META-INF/persistence.xml")
        if (!pXmlSource.exists()) {
            return
        }

        // Stage resources + <jar-file> dependencies inside compileTask.temporaryDir
        File stagingSandboxDir = new File(compileTask.temporaryDir, "persistence-info-sandbox")
        fileSystemOperations.delete { spec ->
            spec.delete(stagingSandboxDir)
        }
        stagingSandboxDir.mkdirs()

        fileSystemOperations.copy { spec ->
            spec.from(resourcesFolder)
            spec.into(stagingSandboxDir)
        }

        File pXmlFile = new File(stagingSandboxDir, "META-INF/persistence.xml")
        List<String> expectedJarPaths = []
        try {
            def xmlParser = new XmlParser(false, false)
            def rootNode = xmlParser.parse(pXmlFile)
            ((List<?>) rootNode.get("persistence-unit")).each { Object unitObj ->
                ((List<?>) ((Node) unitObj).get("jar-file")).each { Object jarNode ->
                    String jarPathText = ((Node) jarNode).text()?.trim()
                    if (jarPathText) {
                        expectedJarPaths.add(jarPathText)
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.warn("⚠️ Warning: Failed to parse persistence.xml: " + e.message)
        }

        Set<File> availableJars = jarFileClasspath.getFiles()
        expectedJarPaths.each { String expectedPath ->
            String simpleJarName = expectedPath.contains('/') ? expectedPath.substring(expectedPath.lastIndexOf('/') + 1) : expectedPath
            File matchingJar = availableJars.find { it.name == simpleJarName }
            if (matchingJar && matchingJar.exists()) {
                File targetStagedFile = new File(stagingSandboxDir, expectedPath)
                targetStagedFile.parentFile.mkdirs()
                Files.copy(matchingJar.toPath(), targetStagedFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }

        // StaticWeave supports in-place weaving when source == target
        execOperations.javaexec { spec ->
            spec.mainClass.set('org.eclipse.persistence.tools.weaving.jpa.StaticWeave')
            spec.classpath = weaveClasspath
            spec.args(
                '-persistenceinfo', stagingSandboxDir.absolutePath,
                '-classpath', compileClasspath.asPath,
                '-loglevel', 'FINE',
                classesFolder.absolutePath,
                classesFolder.absolutePath
            )
        }
    }

}
