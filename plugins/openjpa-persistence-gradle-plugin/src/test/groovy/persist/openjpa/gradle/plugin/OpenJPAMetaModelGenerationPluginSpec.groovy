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

/*
 * Copyright 2024-2026 JPersist
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://apache.org
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package persist.openjpa.gradle.plugin

import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Project
import org.gradle.api.artifacts.DependencySet
import org.gradle.api.plugins.JavaLibraryPlugin
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.testfixtures.ProjectBuilder
import persist.jakarta.gradle.plugin.JakartaPersistencePlugin
import persist.openjpa.gradle.extension.OpenJPAExtension
import spock.lang.Specification
import spock.lang.Unroll

class OpenJPAMetaModelGenerationPluginSpec extends Specification {

    Project project

    def setup() {
        project = ProjectBuilder.builder().build()
    }

    private DependencySet evaluateModelgenProcessorDependencies() {
        project.configurations.getByName('annotationProcessor').incoming.dependencies
        return project.configurations.getByName('modelgenProcessor').allDependencies
    }

    def "registers openjpa extension container with default conventions and source directories"() {
        when:
        project.plugins.apply(OpenJPAMetaModelGenerationPlugin)

        then:
        def container = project.extensions.findByName('openjpa') as NamedDomainObjectContainer<OpenJPAExtension>
        container != null

        def mainExt = container.findByName('main')
        mainExt != null
        mainExt.metaModel != null
        mainExt.metaModel.enabled.get()
        !mainExt.metaModel.logLevel.isPresent()
        !mainExt.metaModel.source.isPresent()
        !mainExt.metaModel.naming.isPresent()
        !mainExt.metaModel.header.isPresent()
        !mainExt.metaModel.addGeneratedAnnotation.isPresent()
        !mainExt.metaModel.processorArtifact.isPresent()

        and: "generated annotationProcessor directory is added to main sourceSet"
        def mainSourceSet = project.sourceSets.getByName('main')
        mainSourceSet.java.srcDirs.any {
            it.path.replace('\\', '/').endsWith('build/generated/sources/annotationProcessor/java/main')
        }
    }

    def "shares the exact same openjpa extension container regardless of plugin application order"() {
        when:
        project.plugins.apply(OpenJPAMetaModelGenerationPlugin)
        def firstContainer = project.extensions.findByName('openjpa')
        project.plugins.apply(OpenJPAPersistencePlugin)
        def secondContainer = project.extensions.findByName('openjpa')

        then:
        firstContainer.is(secondContainer)
    }

    def "falls back to unversioned OpenJPA processor when no OpenJPA dependency is declared"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(OpenJPAMetaModelGenerationPlugin)

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'org.apache.openjpa'
        allDeps[0].name == 'openjpa'
        allDeps[0].version == null
    }

    @Unroll
    def "auto-selects matching processor coordinate and version for #depNotation in #configName"() {
        given:
        if (configName == 'compileOnlyApi') {
            project.plugins.apply(JavaLibraryPlugin)
        }
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(OpenJPAMetaModelGenerationPlugin)
        project.dependencies.add(configName, depNotation)

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        "${allDeps[0].group}:${allDeps[0].name}" == 'org.apache.openjpa:openjpa'
        allDeps[0].version == expectedVersion

        where:
        configName       | depNotation                                     | expectedVersion
        'jpa'            | 'org.apache.openjpa:openjpa:4.0.1'              | '4.0.1'
        'compileOnly'    | 'org.apache.openjpa:openjpa-persistence:3.2.2'  | '3.2.2'
        'compileOnlyApi' | 'org.apache.openjpa:openjpa-kernel:4.0.0'       | '4.0.0'
        'implementation' | 'org.apache.openjpa:openjpa'                    | null
    }

    def "respects processorArtifact override over auto-detected OpenJPA version"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(OpenJPAMetaModelGenerationPlugin)
        project.dependencies.add('implementation', 'org.apache.openjpa:openjpa:4.0.0')

        def container = project.extensions.findByName('openjpa') as NamedDomainObjectContainer<OpenJPAExtension>
        container.getByName('main').metamodel {
            processorArtifact = 'org.apache.openjpa:openjpa:4.0.1'
        }

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'org.apache.openjpa'
        allDeps[0].name == 'openjpa'
        allDeps[0].version == '4.0.1'
    }

    def "skips default processor when user explicitly declares a dependency in modelgenProcessor"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(OpenJPAMetaModelGenerationPlugin)
        project.dependencies.add('modelgenProcessor', 'com.example:custom-openjpa-gen:1.0.0')

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'com.example'
        allDeps[0].name == 'custom-openjpa-gen'
    }

    def "lazily translates metamodel extension options into javac annotation processor compiler arguments"() {
        given:
        project.plugins.apply(OpenJPAMetaModelGenerationPlugin)
        def compileJava = project.tasks.named('compileJava', JavaCompile).get()

        when: "only default enabled convention is present"
        def defaultArgs = compileJava.options.compilerArgumentProviders.collectMany { it.asArguments() as List }

        then:
        defaultArgs == ['-Aopenjpa.metamodel=true']

        when: "all metamodel flags are customized after plugin application"
        def container = project.extensions.findByName('openjpa') as NamedDomainObjectContainer<OpenJPAExtension>
        container.getByName('main').metamodel {
            enabled = false
            logLevel = 'TRACE'
            source = 17
            naming = 'org.example.CustomNaming'
            header = 'Generated by OpenJPA'
            addGeneratedAnnotation = 'false'
        }
        def configuredArgs = compileJava.options.compilerArgumentProviders.collectMany { it.asArguments() as List }

        then:
        configuredArgs == [
            '-Aopenjpa.metamodel=false',
            '-Aopenjpa.log=TRACE',
            '-Aopenjpa.source=17',
            '-Aopenjpa.naming=org.example.CustomNaming',
            '-Aopenjpa.header=Generated by OpenJPA',
            '-Aopenjpa.addGeneratedAnnotation=false'
        ]
    }

}
