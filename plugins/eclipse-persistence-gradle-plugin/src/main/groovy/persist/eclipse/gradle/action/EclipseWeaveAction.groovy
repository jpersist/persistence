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

abstract class EclipseWeaveAction implements Action<Task> {

    private static final Logger LOGGER = Logging.getLogger(EclipseWeaveAction)

    abstract DirectoryProperty getResourcesDir()
    abstract ConfigurableFileCollection getWeaveClasspath()
    abstract ConfigurableFileCollection getCompileClasspath()
    abstract ConfigurableFileCollection getJarFileClasspath()

    @Inject
    abstract FileSystemOperations getFileSystemOperations()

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
