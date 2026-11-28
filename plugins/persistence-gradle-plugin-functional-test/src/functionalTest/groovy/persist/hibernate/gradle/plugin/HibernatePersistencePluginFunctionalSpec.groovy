package persist.hibernate.gradle.plugin

import org.gradle.testkit.runner.TaskOutcome

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

import org.gradle.testkit.runner.GradleRunner

import spock.lang.Specification
import spock.lang.TempDir

import java.util.jar.JarFile

class HibernatePersistencePluginFunctionalSpec extends Specification {

    // Indicates whether the JaCoCo agent is active for coverage collection
    static final boolean JACOCO_ACTIVE = System.getProperty('jacocoAgentJvmArg') != null

    // Isolated sandbox directory refreshed before every feature method
    @TempDir
    Path projectDir

    def setup() {
        def resourceUrl = getClass().classLoader.getResource("test-hibernate-persistence-module")
        assert resourceUrl != null : "The resource template 'test-hibernate-persistence-module' could not be found!"

        Path sourceTemplateDir = Paths.get(resourceUrl.toURI())

        // Walk the static directory tree and copy files into our execution sandbox
        Files.walk(sourceTemplateDir).forEach { sourcePath ->
            Path targetPath = projectDir.resolve(sourceTemplateDir.relativize(sourcePath))
            if (Files.isDirectory(sourcePath)) {
                Files.createDirectories(targetPath)
            } else {
                Files.copy(sourcePath, targetPath)
            }
        }
    }

    def "plugin generates jpa metamodel and bundles it inside the jar archive"() {
        given:
        def runner = createRunner()

        when:
        def result = runner.build()

        then:
        result.task(":compileJava").outcome == TaskOutcome.SUCCESS
        result.task(":compileTestJava") == null
        result.task(":hibernateEnhanceClasses").outcome == TaskOutcome.SUCCESS
        result.task(":hibernateEnhanceTestClasses") == null
        // Now persistence unit present in persistence.xml are auto-registered
        result.task(":processPersistenceDescriptor").outcome == TaskOutcome.SUCCESS
        result.task(":jar").outcome == TaskOutcome.SUCCESS

        // Asserting against real logs intercepted from enhancement task
        result.output.contains('Successfully enhanced class : org.hibernate.persistence.entity.Person')
        result.output.contains('Skipping class (unmodified) : org.hibernate.persistence.entity.Person_')
        result.output.contains('Skipping class (unmodified) : org.hibernate.persistence.entity.Person$Gender')

        // Verify distribution archive layout paths
        File jarFile = new File(projectDir.toFile(), "build/libs/test-hibernate-persistence-module.jar")
        jarFile.exists()

        and: "the compiled and statically enhanced class is present in the final packaged archive"
        JarFile archive = new JarFile(jarFile)
        try {
            def personEntry = archive.getJarEntry('org/hibernate/persistence/entity/Person.class')
            assert personEntry != null
            assert archive.getJarEntry('org/hibernate/persistence/entity/Person_.class') != null

            // Verify the packaged Person.class is the enhanced version, not the raw compileJava output
            byte[] classBytes = archive.getInputStream(personEntry).bytes
            String constantPoolText = new String(classBytes, 'ISO-8859-1')
            assert constantPoolText.contains('org/hibernate/engine/spi/ManagedEntity')
            assert constantPoolText.contains('$$_hibernate_')
        } finally {
            archive.close()
        }
    }

    def "plugin applies successfully and builds downstream tasks with configuration cache support"() {
        given:
        def runner = createRunner()

        when: "First execution path checks compilation graph configurations"
        def firstResult = runner.build()

        then:
        firstResult.task(":compileJava").outcome == TaskOutcome.SUCCESS
        firstResult.task(":compileTestJava") == null
        firstResult.task(":hibernateEnhanceClasses").outcome == TaskOutcome.SUCCESS
        firstResult.task(":hibernateEnhanceTestClasses") == null
        firstResult.task(":jar").outcome == TaskOutcome.SUCCESS
        JACOCO_ACTIVE || firstResult.output.contains("Configuration cache entry stored.")

        when: "Second run with zero modification boundaries"
        def secondResult = runner.build()

        then: "Incremental tracking bypasses overhead execution loops cleanly"
        JACOCO_ACTIVE || secondResult.output.contains("Configuration cache entry reused.")
        secondResult.task(":compileJava").outcome == TaskOutcome.SUCCESS    // Becomes up-to-date from the third build
        secondResult.task(":compileTestJava") == null
        secondResult.task(":hibernateEnhanceClasses").outcome == TaskOutcome.UP_TO_DATE
        secondResult.task(":hibernateEnhanceTestClasses") == null
        secondResult.task(":jar").outcome == TaskOutcome.UP_TO_DATE
    }

    private GradleRunner createRunner() {
        def jacocoAgentJvmArg = System.getProperty('jacocoAgentJvmArg')
        def jacocoDestFile = System.getProperty('jacocoDestFile')

        def arguments = ['jar', '--stacktrace', '--configuration-cache']

        def runner = GradleRunner.create()
            .withProjectDir(projectDir.toFile())
            .withArguments(arguments)
            .withPluginClasspath()

        // Forward the JaCoCo agent to the TestKit JVM so coverage is collected on plugin code
        // Extract the agent jar path from the original arg and reconstruct with the correct
        // destfile and append=true so data merges into the functional test's .exec file
        if (jacocoAgentJvmArg) {
            def agentJar = (jacocoAgentJvmArg =~ /-javaagent:(.+?)=/)[0][1]
            runner.withJvmArguments("-javaagent:${agentJar}=destfile=${jacocoDestFile},append=true,jmx=false")
        }

        return runner
    }

}
