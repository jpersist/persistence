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

package persist.eclipse.gradle.plugin

import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Project
import org.gradle.api.artifacts.DependencySet
import org.gradle.api.plugins.JavaLibraryPlugin
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.testfixtures.ProjectBuilder
import persist.eclipse.gradle.extension.EclipselinkExtension
import persist.jakarta.gradle.plugin.JakartaPersistencePlugin
import spock.lang.Specification
import spock.lang.Unroll

class EclipseJpaModelgenPluginSpec extends Specification {

    Project project

    def setup() {
        project = ProjectBuilder.builder().build()
    }

    private DependencySet evaluateModelgenProcessorDependencies() {
        project.configurations.getByName('annotationProcessor').incoming.dependencies
        return project.configurations.getByName('modelgenProcessor').allDependencies
    }

    def "registers eclipselink extension container with default conventions and source directories"() {
        when:
        project.plugins.apply(EclipseJpaModelgenPlugin)

        then:
        def container = project.extensions.findByName('eclipselink') as NamedDomainObjectContainer<EclipselinkExtension>
        container != null

        def mainExt = container.findByName('main')
        mainExt != null
        mainExt.jpaModelgen != null
        mainExt.jpaModelgen.resourcesDirectory.isPresent()
        !mainExt.jpaModelgen.processorArtifact.isPresent()
        mainExt.jpaModelgen.options.get().isEmpty()

        and: "generated annotationProcessor directory is added to main sourceSet"
        def mainSourceSet = project.sourceSets.getByName('main')
        mainSourceSet.java.srcDirs.any {
            it.path.replace('\\', '/').endsWith('build/generated/sources/annotationProcessor/java/main')
        }
    }

    def "shares the exact same eclipselink extension container regardless of plugin application order"() {
        when:
        project.plugins.apply(EclipseJpaModelgenPlugin)
        def firstContainer = project.extensions.findByName('eclipselink')
        project.plugins.apply(EclipsePersistencePlugin)
        def secondContainer = project.extensions.findByName('eclipselink')

        then:
        firstContainer.is(secondContainer)
    }

    def "falls back to unversioned EclipseLink processor when no EclipseLink dependency is declared"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(EclipseJpaModelgenPlugin)

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'org.eclipse.persistence'
        allDeps[0].name == 'org.eclipse.persistence.jpa.modelgen.processor'
        allDeps[0].version == null
    }

    @Unroll
    def "auto-selects matching processor coordinate and version for #depNotation in #configName"() {
        given:
        if (configName == 'compileOnlyApi') {
            project.plugins.apply(JavaLibraryPlugin)
        }
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(EclipseJpaModelgenPlugin)
        project.dependencies.add(configName, depNotation)

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        "${allDeps[0].group}:${allDeps[0].name}" == 'org.eclipse.persistence:org.eclipse.persistence.jpa.modelgen.processor'
        allDeps[0].version == expectedVersion

        where:
        configName       | depNotation                                             | expectedVersion
        'jpa'            | 'org.eclipse.persistence:org.eclipse.persistence.jpa:4.0.5' | '4.0.5'
        'compileOnly'    | 'org.eclipse.persistence:org.eclipse.persistence.jpa:2.7.15'| '2.7.15'
        'compileOnlyApi' | 'org.eclipse.persistence:eclipselink:4.0.4'             | '4.0.4'
        'implementation' | 'org.eclipse.persistence:org.eclipse.persistence.jpa'   | null
    }

    def "respects processorArtifact override over auto-detected EclipseLink version"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(EclipseJpaModelgenPlugin)
        project.dependencies.add('implementation', 'org.eclipse.persistence:org.eclipse.persistence.jpa:4.0.5')

        def container = project.extensions.findByName('eclipselink') as NamedDomainObjectContainer<EclipselinkExtension>
        container.getByName('main').jpaModelgen {
            processorArtifact = 'org.eclipse.persistence:org.eclipse.persistence.jpa.modelgen.processor:4.0.6'
        }

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'org.eclipse.persistence'
        allDeps[0].name == 'org.eclipse.persistence.jpa.modelgen.processor'
        allDeps[0].version == '4.0.6'
    }

    def "skips default processor when user explicitly declares a dependency in modelgenProcessor"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(EclipseJpaModelgenPlugin)
        project.dependencies.add('modelgenProcessor', 'com.example:custom-eclipselink-gen:1.0.0')

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'com.example'
        allDeps[0].name == 'custom-eclipselink-gen'
    }

    def "translates resourcesDirectory and options into javac annotation processor compiler arguments"() {
        given:
        project.plugins.apply(EclipseJpaModelgenPlugin)
        def container = project.extensions.findByName('eclipselink') as NamedDomainObjectContainer<EclipselinkExtension>
        container.getByName('main').jpaModelgen {
            resourcesDirectory = 'src/custom/resources'
            option('eclipselink.canonicalmodel.suffix', 'Meta')
        }

        def compileJava = project.tasks.named('compileJava', JavaCompile).get()

        when:
        def args = compileJava.options.compilerArgumentProviders.collectMany { it.asArguments() as List }

        then:
        args.size() == 2
        args[0].startsWith('-Aeclipselink.persistencexml=')
        args[0].replace('\\', '/').endsWith('src/custom/resources/META-INF/persistence.xml')
        args[1] == '-Aeclipselink.canonicalmodel.suffix=Meta'
    }

}
