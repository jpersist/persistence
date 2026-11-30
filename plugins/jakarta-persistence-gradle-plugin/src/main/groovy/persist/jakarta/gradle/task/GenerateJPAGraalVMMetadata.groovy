package persist.jakarta.gradle.task

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.ChangeType
import org.gradle.work.Incremental
import org.gradle.work.InputChanges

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
     * The input source files collection tracking active Java source code files ({@code .java}).
     * Monitored incrementally to detect additions, modifications, and removals
     * without relying on compiler output timestamps.
     *
     * @return The configurable file collection of tracked source files.
     */
    @Incremental
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract ConfigurableFileCollection getSourceFiles()

    /**
     * The compiled, ASM-discovered fully qualified class names from the source set.
     *
     * @return The lazy list property tracking the entity class names.
     */
    @Input
    abstract ListProperty<String> getIncludedClasses()

    /**
     * The set of XML mapping file paths (e.g. {@code META-INF/orm.xml}) to register in {@code resource-config.json}.
     *
     * @return The lazy set property tracking mapping file paths.
     * @since 1.10.0
     */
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
    }

    /**
     * Generates the {@code reflect-config.json} and {@code resource-config.json} files
     * from the discovered JPA entity classes and configured mapping files.
     * <p>
     * When executed incrementally, only the source files that have changed since the
     * previous run are processed: removed classes are evicted from the existing JSON
     * baseline while added or modified classes are upserted. If the previous output
     * file is missing or corrupt, execution falls back to a full pass automatically.
     * </p>
     * <p>
     * Each class name is emitted as a JSON object with {@code allDeclaredConstructors},
     * {@code allDeclaredFields}, and {@code allDeclaredMethods} set to {@code true},
     * following the GraalVM native-image reflection metadata specification.
     * Persistence descriptors ({@code META-INF/persistence.xml}) and mapping resources
     * are emitted into {@code resource-config.json} as pattern-matched resources.
     * </p>
     *
     * @param inputChanges The Gradle incremental input changes descriptor.
     */
    @TaskAction
    void generate(InputChanges inputChanges) {
        File reflectFile = reflectConfigFile.get().asFile
        File resourceFile = resourceConfigFile.get().asFile

        List<String> activeClasses = includedClasses.get()
        Set<String> mappingFilePaths = mappingFiles.getOrElse([] as Set<String>)

        // Register active entity classes in reflect config file
        Helper.registerEntityClasses(inputChanges, activeClasses, reflectFile)
        // Register 'persistence.xml' and mapping files (e.g. 'orm.xml') in resource config file
        Helper.registerMappingFiles(mappingFilePaths, resourceFile)
    }

    /**
     * Internal helper providing factory methods for GraalVM reflection and resource metadata records.
     */
    private static class Helper {

        /**
         * Registers active JPA entity classes in the GraalVM reflection configuration output file,
         * processing incremental changes when available.
         *
         * @param inputChanges  The Gradle incremental input changes descriptor.
         * @param activeClasses The list of active entity class names.
         * @param outputFile    The target reflection configuration JSON file.
         */
        private static void registerEntityClasses(InputChanges inputChanges, List<String> activeClasses, File outputFile) {
            boolean isIncrementalPass = inputChanges.incremental

            List<Map<String, Object>> finalEntries = []

            // Setup baseline structural maps for GraalVM reflection contracts
            List<Map<String, Object>> existingEntries = []

            // If incremental and the file already exists, load current baseline state
            if (isIncrementalPass && outputFile.exists() && outputFile.length() > 0) {
                try {
                    existingEntries = (List<Map<String, Object>>) new JsonSlurper().parse(outputFile)
                } catch (Exception ignored) {
                    isIncrementalPass = false // Fallback to full pass if json is corrupt
                }
            }

            if (isIncrementalPass) {
                // Re-use unchanged entries from baseline state
                finalEntries.addAll(existingEntries)

                inputChanges.getFileChanges(getSourceFiles()).each { change ->
                    if (change.file.name.endsWith('.java')) {
                        String relativePath = change.normalizedPath
                        String className = relativePath.substring(0, relativePath.lastIndexOf('.java')).replace('/', '.')

                        if (change.changeType == ChangeType.REMOVED) {
                            finalEntries.removeIf { it.name == className }
                        } else if (activeClasses.contains(className)) {
                            // Evict old mapping if present before appending updated metadata
                            finalEntries.removeIf { it.name == className }
                            finalEntries.add(buildGraalVMMetadataRecord(className))
                        }
                    }
                }
            } else {
                // Full pass execution path: map all active classes directly
                activeClasses.each { className ->
                    finalEntries.add(buildGraalVMMetadataRecord(className))
                }
            }

            // Write the pretty-printed structured JSON metadata file back to disk
            writePayloadToFile(finalEntries, outputFile)
        }

        /**
         * Registers persistence descriptor and XML mapping resource patterns in the GraalVM
         * resource configuration output file.
         *
         * @param mappingFiles The set of configured mapping file resource paths.
         * @param outputFile   The target resource configuration JSON file.
         */
        private static void registerMappingFiles(Set<String> mappingFiles, File outputFile) {
            Set<String> resourcePaths = new LinkedHashSet<>()
            resourcePaths.add("META-INF/persistence.xml")

            // Include any custom mapping files (e.g. META-INF/orm.xml) configured on persistence units
            mappingFiles.each { String path ->
                if (path != null && !path.trim().isEmpty()) {
                    resourcePaths.add(path.trim())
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

            writePayloadToFile(resourcePayload, outputFile)
        }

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
