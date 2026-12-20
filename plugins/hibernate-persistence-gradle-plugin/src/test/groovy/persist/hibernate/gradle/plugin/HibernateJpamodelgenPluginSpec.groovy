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

package persist.hibernate.gradle.plugin

import org.gradle.api.Project
import org.gradle.api.artifacts.DependencySet
import org.gradle.api.plugins.JavaLibraryPlugin
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.testfixtures.ProjectBuilder
import persist.hibernate.gradle.extension.HibernateExtension
import persist.jakarta.gradle.plugin.JakartaPersistencePlugin
import spock.lang.Specification
import spock.lang.Unroll

class HibernateJpamodelgenPluginSpec extends Specification {

    Project project

    def setup() {
        project = ProjectBuilder.builder().build()
    }

    /**
     * Triggers Gradle's {@code defaultDependencies} evaluation on {@code modelgenProcessor}
     * via the resolvable {@code annotationProcessor} configuration without performing network I/O.
     */
    private DependencySet evaluateModelgenProcessorDependencies() {
        project.configurations.getByName('annotationProcessor').incoming.dependencies
        return project.configurations.getByName('modelgenProcessor').allDependencies
    }

    def "registers hibernate extension with default modelgen properties and source directories"() {
        when:
        project.plugins.apply(HibernateJpamodelgenPlugin)

        then:
        def hibernateExt = project.extensions.findByType(HibernateExtension)
        hibernateExt != null
        hibernateExt.modelgen != null
        !hibernateExt.modelgen.suppressJakartaData.get()
        !hibernateExt.modelgen.addGeneratedAnnotation.isPresent()
        !hibernateExt.modelgen.addGenerationDate.isPresent()
        !hibernateExt.modelgen.processorArtifact.isPresent()

        and: "generated annotationProcessor directory is added to main sourceSet"
        def mainSourceSet = project.sourceSets.getByName('main')
        mainSourceSet.java.srcDirs.any {
            it.path.replace('\\', '/').endsWith('build/generated/sources/annotationProcessor/java/main')
        }
    }

    def "shares the exact same HibernateExtension instance regardless of plugin application order"() {
        when:
        project.plugins.apply(HibernateJpamodelgenPlugin)
        project.plugins.apply(HibernatePersistencePlugin)

        then:
        project.extensions.getByType(HibernateExtension).is(JakartaPersistencePlugin.findOrCreateExtension(project, 'hibernate', HibernateExtension))
    }

    def "provisions hibernate-jpamodelgen by default when Hibernate 6 is declared"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(HibernateJpamodelgenPlugin)
        project.dependencies.add('jpa', 'org.hibernate.orm:hibernate-platform:6.6.56.Final')

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'org.hibernate.orm'
        allDeps[0].name == 'hibernate-jpamodelgen'
    }

    def "respects processorArtifact override over auto-detected Hibernate version"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(HibernateJpamodelgenPlugin)
        project.dependencies.add('jpa', 'org.hibernate.orm:hibernate-platform:6.6.56.Final')

        project.extensions.getByType(HibernateExtension).modelgen {
            processorArtifact = 'org.hibernate.orm:hibernate-processor:7.0.0.Final'
        }

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'org.hibernate.orm'
        allDeps[0].name == 'hibernate-processor'
        allDeps[0].version == '7.0.0.Final'
    }

    def "skips default processor when user explicitly declares a dependency in modelgenProcessor"() {
        given:
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(HibernateJpamodelgenPlugin)
        project.dependencies.add('modelgenProcessor', 'com.example:custom-metamodel-gen:1.0.0')

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        allDeps[0].group == 'com.example'
        allDeps[0].name == 'custom-metamodel-gen'
    }

    def "translates modelgen extension flags into javac annotation processor compiler arguments"() {
        given:
        project.plugins.apply(HibernateJpamodelgenPlugin)
        def compileJava = project.tasks.named('compileJava', JavaCompile).get()

        when: "all flags are left at defaults"
        def defaultArgs = compileJava.options.compilerArgumentProviders.collectMany {
            it.asArguments() as List
        }

        then:
        defaultArgs.isEmpty()

        when: "all modelgen flags are configured"
        project.extensions.getByType(HibernateExtension).modelgen {
            suppressJakartaData = true
            addGeneratedAnnotation = false
            addGenerationDate = true
        }
        def configuredArgs = compileJava.options.compilerArgumentProviders.collectMany {
            it.asArguments() as List
        }

        then:
        configuredArgs == [
            '-AsuppressJakartaDataMetamodel=true',
            '-AaddGeneratedAnnotation=false',
            '-AaddGenerationDate=true'
        ]
    }

    @Unroll
    def "auto-selects matching processor coordinate and version for #depNotation in #configName"() {
        given:
        if (configName == 'compileOnlyApi') {
            project.plugins.apply(JavaLibraryPlugin)
        }
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(HibernateJpamodelgenPlugin)
        project.dependencies.add(configName, depNotation)

        when:
        def allDeps = evaluateModelgenProcessorDependencies()

        then:
        allDeps.size() == 1
        "${allDeps[0].group}:${allDeps[0].name}" == expectedCoord
        allDeps[0].version == expectedVersion

        where:
        configName       | depNotation                                         | expectedCoord                             | expectedVersion
        'implementation' | 'org.hibernate:hibernate-core:5.6.15.Final'         | 'org.hibernate:hibernate-jpamodelgen'     | '5.6.15.Final'
        'implementation' | 'org.hibernate:hibernate-core'                      | 'org.hibernate:hibernate-jpamodelgen'     | null
        'jpa'            | 'org.hibernate.orm:hibernate-platform:6.6.56.Final' | 'org.hibernate.orm:hibernate-jpamodelgen' | null
        'implementation' | 'org.hibernate.orm:hibernate-core:6.6.56.Final'     | 'org.hibernate.orm:hibernate-jpamodelgen' | '6.6.56.Final'
        'jpa'            | 'org.hibernate.orm:hibernate-platform:7.0.0.Final'  | 'org.hibernate.orm:hibernate-processor'   | null
        'compileOnly'    | 'org.hibernate.orm:hibernate-core:7.1.0.CR1'        | 'org.hibernate.orm:hibernate-processor'   | '7.1.0.CR1'
        'compileOnlyApi' | 'org.hibernate.orm:hibernate-core:7.0.2.Final'      | 'org.hibernate.orm:hibernate-processor'   | '7.0.2.Final'
        'implementation' | 'org.hibernate.orm:hibernate-core:8.0.0.Final'      | 'org.hibernate.orm:hibernate-processor'   | '8.0.0.Final'
    }

}
