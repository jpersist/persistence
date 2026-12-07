package persist.jakarta.gradle.task

import groovy.json.JsonOutput
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

import javax.inject.Inject

/**
 * Generates GraalVM native image metadata configuration files ({@code reflect-config.json}
 * and {@code resource-config.json}) containing all discovered JPA entity metadata classes
 * and XML mapping resources to support AOT compilation and reflection.
 *
 * @since 1.5.0
 */
@CacheableTask
abstract class GenerateJPAGraalVMMetadata extends DefaultTask {

    /**
     * The compiled, ASM-discovered fully qualified class names from the source set.
     *
     * @return The lazy list property tracking the entity class names.
     */
    @Input
    abstract ListProperty<String> getIncludedClasses()

    @Optional
    @Input
    abstract SetProperty<String> getResourceFiles()

    /**
     * The set of XML mapping file paths (e.g. {@code META-INF/orm.xml}) to register in {@code resource-config.json}.
     *
     * @return The lazy set property tracking mapping file paths.
     * @since 1.10.0
     */
    @Deprecated
    @Optional
    @Input
    abstract SetProperty<String> getMappingFiles()

    /**
     * The location where the final {@code reflect-config.json} will be written.
     *
     * <p>This is the primary output property for the task. It replaces the
     * deprecated {@link #getOutputFile()} property.
     *
     * @return The lazy file property tracking the output file location.
     * @since 1.8.0
     */
    @OutputFile
    abstract RegularFileProperty getReflectConfigFile()

    /**
     * The location where the final {@code reflect-config.json} will be written.
     *
     * @return The lazy file property tracking the output file location.
     * @deprecated Use {@link #getReflectConfigFile()} instead. This property is
     * retained for backward compatibility and will be removed in a future release.
     */
    @Internal
    @Deprecated
    abstract RegularFileProperty getOutputFile()

    /**
     * The location where the final {@code resource-config.json} will be written.
     *
     * @return The lazy file property tracking the resource configuration output file location.
     * @since 1.10.0
     */
    @OutputFile
    abstract RegularFileProperty getResourceConfigFile()

    /**
     * Creates a new instance of {@link GenerateJPAGraalVMMetadata} and configures default conventions.
     */
    @Inject
    GenerateJPAGraalVMMetadata() {
        getReflectConfigFile().convention(getOutputFile())
        getResourceFiles().convention(getMappingFiles())
    }

    /**
     * Generates the {@code reflect-config.json} and {@code resource-config.json} files
     * from the discovered JPA entity classes and configured mapping files.
     * <p>
     * Each class name is emitted as a JSON object with {@code allDeclaredConstructors},
     * {@code allDeclaredFields}, and {@code allDeclaredMethods} set to {@code true},
     * following the GraalVM native-image reflection metadata specification.
     * Persistence descriptors ({@code META-INF/persistence.xml}) and mapping resources
     * are emitted into {@code resource-config.json} as pattern-matched resources.
     * </p>
     */
    @TaskAction
    void generate() {
        File reflectFile = reflectConfigFile.get().asFile
        File resourceFile = resourceConfigFile.get().asFile

        List<String> activeClasses = includedClasses.get()
        Set<String> resourceFilePaths = this.resourceFiles.getOrElse([] as Set<String>)

        // Register active entity classes in reflect-config.json
        registerEntityClasses(activeClasses, reflectFile)

        // Register 'persistence.xml', mapping files (e.g. 'orm.xml'), and managed entity .class resources
        registerResources(activeClasses, resourceFilePaths, resourceFile)
    }

    /**
     * Registers active JPA entity classes in the GraalVM reflection configuration output file.
     *
     * @param activeClasses The list of active entity class names.
     * @param outputFile    The target reflection configuration JSON file.
     */
    private static void registerEntityClasses(List<String> activeClasses, File outputFile) {
        List<Map<String, ?>> finalEntries = activeClasses.collect { String className ->
            Helper.buildGraalVMMetadataRecord(className)
        }

        // Write the pretty-printed structured JSON metadata file back to disk
        Helper.writePayloadToFile(finalEntries, outputFile)
    }

    /**
     * Registers persistence descriptor, XML mapping resource patterns, and managed
     * entity {@code .class} resource patterns in the GraalVM resource configuration file.
     *
     * @param activeClasses The list of discovered JPA managed class names.
     * @param resourceFiles The set of resource file paths.
     * @param outputFile    The target resource configuration JSON file.
     */
    private static void registerResources(List<String> activeClasses, Set<String> resourceFiles, File outputFile) {
        Set<String> resourcePaths = new LinkedHashSet<>()

        // Include any custom mapping files (e.g. META-INF/orm.xml) configured on persistence units
        resourceFiles.each { String path ->
            if (path != null && !path.trim().isEmpty()) {
                resourcePaths.add(path.trim())
            }
        }

        activeClasses.each { String className ->
            if (className != null && !className.trim().isEmpty()) {
                resourcePaths.add("${className.trim().replace('.', '/')}.class")
            }
        }

        def includes = resourcePaths.collect { String path ->
            [pattern: "\\Q${path}\\E".toString()]
        }

        def resourcePayload = [
            resources: [
                includes: includes
            ]
        ]

        Helper.writePayloadToFile(resourcePayload, outputFile)
    }

    /**
     * Internal helper providing factory methods for GraalVM reflection and resource metadata records.
     */
    private static class Helper {

        /**
         * Writes a JSON payload to the specified output file with UTF-8 encoding and pretty-printing.
         *
         * @param payload The payload object to serialize as JSON.
         * @param file    The destination output file.
         */
        private static void writePayloadToFile(Object payload, File file) {
            file.parentFile.mkdirs()
            file.setText(JsonOutput.prettyPrint(JsonOutput.toJson(payload)), 'UTF-8')
        }

        /**
         * Builds a single GraalVM {@code reflect-config.json} entry for the given class.
         *
         * @param className The fully qualified class name.
         * @return A map representing the reflection metadata record.
         */
        private static Map<String, ?> buildGraalVMMetadataRecord(String className) {
            return [
                name: className,
                allDeclaredConstructors: true,
                allDeclaredFields: true,
                allDeclaredMethods: true
            ]
        }

    }

}
