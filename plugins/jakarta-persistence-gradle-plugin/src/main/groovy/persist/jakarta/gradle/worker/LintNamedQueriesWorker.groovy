package persist.jakarta.gradle.worker

import groovy.io.FileType
import groovy.json.JsonOutput
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.logging.Logger
import org.gradle.api.logging.Logging
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.workers.WorkAction
import org.gradle.workers.WorkParameters
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Opcodes
import persist.jakarta.gradle.util.LintSarifSupport
import persist.jakarta.gradle.util.PersistenceServiceResolver
import persistence.tools.NamedObjectDescriptor
import persistence.tools.NamedObjectParser
import persistence.tools.spi.NamedObjectParserFactory

/**
 * Parameters required by the {@link LintNamedQueriesWorker}.
 * <p>
 * Carries the calling task name, compiled classes directory, JPA version,
 * linter behaviour options, and report output destination into the isolated
 * worker process.
 * </p>
 *
 * @since 1.6.0
 */
interface LintNamedQueriesParameters extends WorkParameters {

    /**
     * The name of the calling Gradle task.
     *
     * @return The property tracking the task name.
     */
    Property<String> getTaskName()

    /**
     * The JPA specification version for annotation namespace resolution.
     *
     * @return The property tracking the JPA specification version.
     */
    Property<String> getJpaVersion()

    /**
     * Whether errors should fail the build ({@code true}) or be logged as warnings.
     *
     * @return The property tracking the build failure strategy on errors.
     */
    Property<Boolean> getFailOnError()

    /**
     * Whether sub-critical style warnings should be suppressed.
     *
     * @return The property tracking the warning suppression strategy.
     */
    Property<Boolean> getIgnoreWarnings()

    /**
     * Vendor-specific configuration settings forwarded to {@link NamedObjectParserFactory}.
     *
     * @return The map property tracking custom linter provider settings.
     */
    MapProperty<String, Object> getSettings()

    MapProperty<String, String> getSeverityOverrides()

    /**
     * The directory containing compiled {@code .class} files to scan.
     *
     * @return The directory property tracking the compiled classes folder.
     */
    DirectoryProperty getCompiledClassesDir()

    /**
     * The destination file where the structured JSON diagnostic report is written.
     *
     * @return The file property tracking the JSON report output location.
     */
    RegularFileProperty getLintReportFile()

    RegularFileProperty getSarifReportFile()

}

/**
 * An isolated Worker Action that performs bytecode sweeping and query AST
 * validation inside an isolated worker process.
 * <p>
 * The worker scans all {@code .class} files in the compiled output directory
 * using ASM to discover {@code @NamedQuery} and
 * {@code @NamedStoredProcedureQuery} annotations. Discovered queries are then
 * validated using an ANTLR4-based parser loaded via the
 * {@link persistence.tools.spi.NamedObjectParserFactory} SPI contract.
 * Parameter naming conventions are checked against strict camelCase rules.
 * </p>
 *
 * @since 1.6.0
 * @see persist.jakarta.gradle.task.LintNamedQueries
 */
abstract class LintNamedQueriesWorker implements WorkAction<LintNamedQueriesParameters> {

    /** Logger instance used to report query linting progress and diagnostics. */
    private final Logger logger = Logging.getLogger(LintNamedQueriesWorker)

    /**
     * Executes the named query lint analysis inside the isolated worker process.
     * <p>
     * Scans compiled class files using ASM to discover {@code @NamedQuery} and
     * {@code @NamedStoredProcedureQuery} annotations, then validates query syntax
     * via the SPI-loaded ANTLR4 parser and checks parameter naming conventions.
     * Supports both full sweep and incremental delta passes.
     * </p>
     */
    @Override
    void execute() {
        def log = logger

        String taskName = parameters.taskName.get()
        File classesDir = parameters.compiledClassesDir.get().asFile
        String jpaVersion = parameters.jpaVersion.get()
        boolean failOnError = parameters.failOnError.get()
        boolean ignoreWarnings = parameters.ignoreWarnings.get()
        Map<String, Object> providerSettings = parameters.settings.getOrElse([:])
        Map<String, String> overriddenSeverities = parameters.severityOverrides.getOrElse([:])
        File reportFile = parameters.lintReportFile.get().asFile
        File sarifFile = parameters.sarifReportFile.getOrNull()?.asFile

        Map<String, String> discoveredQueries = [:]
        Map<String, String> queryDeclaringClasses = [:]
        Map<String, Map<String, Set<String>>> discoveredProcedures = [:]
        Map<String, String> procedureDeclaringClasses = [:]
        List<String> discoveredClasses = []
        List<Map<String, Object>> diagnostics = []

        // 1. ASM Bytecode Sweep Channel
        log.lifecycle("⏳ Performing complete structural sweep linter pass over: ${classesDir.name}...")
        classesDir.traverse(type: FileType.FILES, nameFilter: ~/.*\.class$/) { File classFile ->
            Helper.sweepClassFile(log, classFile, discoveredQueries, queryDeclaringClasses, discoveredProcedures, procedureDeclaringClasses, discoveredClasses)
        }

        int totalObjects = discoveredQueries.size() + discoveredProcedures.size()

        if (totalObjects == 0) {
            log.lifecycle("✅ No named metadata configurations declared in this source set. Pass complete.")
            writeReport(reportFile, taskName, discoveredClasses.size(), 0, 0, 0, 0, diagnostics)
            sarifFile?.with { file ->
                LintSarifSupport.writeSarifReport(file, 'JPersist NamedQueryLinter', diagnostics)
            }
            return
        }

        log.lifecycle("📊 Discovered ${totalObjects} static structural items to validate.")

        int errorCount = 0
        int warningCount = 0

        // 2. SPI Parser Validation Pipeline
        try {
            def factory = Helper.resolveParserFactory(jpaVersion)

            factory.newNamedObjectParser(discoveredClasses, providerSettings).withCloseable { NamedObjectParser namedObjectParser ->
                log.lifecycle("✅ In-memory verification metamodel generated successfully.")

                // 3a. Validate @NamedQuery definitions
                int[] queryCounts = Helper.validateDiscoveredQueries(log, namedObjectParser, discoveredQueries, queryDeclaringClasses, ignoreWarnings, diagnostics, overriddenSeverities)
                errorCount += queryCounts[0]
                warningCount += queryCounts[1]

                // 3b. Validate @NamedStoredProcedureQuery definitions
                int[] procCounts = Helper.validateDiscoveredStoredProcedures(log, namedObjectParser, discoveredProcedures, procedureDeclaringClasses, ignoreWarnings, diagnostics, overriddenSeverities)
                errorCount += procCounts[0]
                warningCount += procCounts[1]
            }
        } catch (Exception e) {
            log.error("❌ Critical: Metamodel initialization crash: " + e.getMessage())
            writeReport(reportFile, taskName, discoveredClasses.size(), discoveredQueries.size(), discoveredProcedures.size(), 1, warningCount, diagnostics)
            sarifFile?.with { file ->
                LintSarifSupport.writeSarifReport(file, 'JPersist NamedQueryLinter', diagnostics)
            }
            if (failOnError) {
                throw new GradleException("JPersist Linter failed on setup configuration.", e)
            }
            return
        }

        // 4. Write deterministic JSON diagnostic report
        writeReport(
            reportFile,
            taskName,
            discoveredClasses.size(),
            discoveredQueries.size(),
            discoveredProcedures.size(),
            errorCount,
            warningCount,
            diagnostics
        )
        sarifFile?.with { file ->
            LintSarifSupport.writeSarifReport(file, 'JPersist NamedQueryLinter', diagnostics)
        }

        if (errorCount > 0) {
            String summary = "JPersist Static Linter found ${errorCount} structural metadata error(s) and ${warningCount} warning(s)."
            if (failOnError) {
                throw new GradleException(summary)
            }
            log.warn("⚠️ ${summary} (failOnError=false)")
        } else {
            log.lifecycle("✅ All processed static metadata structures validated successfully!")
        }
    }

    /**
     * Serializes the named query and stored procedure lint metrics and diagnostics
     * into a pretty-printed UTF-8 JSON report file.
     *
     * @param reportFile          The destination JSON report file to write.
     * @param taskName            The name of the executing Gradle task.
     * @param inspectedClasses    The total number of discovered JPA entity classes.
     * @param inspectedQueries    The total number of discovered {@code @NamedQuery} definitions.
     * @param inspectedProcedures The total number of discovered {@code @NamedStoredProcedureQuery} definitions.
     * @param errorCount          The total number of validation errors detected.
     * @param warningCount        The total number of style warnings detected.
     * @param diagnostics         The structured list of error and warning diagnostic entries.
     */
    private static void writeReport(File reportFile,
                                    String taskName,
                                    int inspectedClasses,
                                    int inspectedQueries,
                                    int inspectedProcedures,
                                    int errorCount,
                                    int warningCount,
                                    List<Map<String, Object>> diagnostics) {
        Map<String, Object> reportPayload = [
            taskName           : taskName,
            inspectedClasses   : inspectedClasses,
            inspectedQueries   : inspectedQueries,
            inspectedProcedures: inspectedProcedures,
            errorCount         : errorCount,
            warningCount       : warningCount,
            diagnostics        : diagnostics
        ]
        reportFile.parentFile?.mkdirs()
        reportFile.setText(JsonOutput.prettyPrint(JsonOutput.toJson(reportPayload)), 'UTF-8')
    }

    /**
     * ASM {@link ClassVisitor} that scans compiled class files for JPA annotation
     * metadata, collecting {@code @NamedQuery} and {@code @NamedStoredProcedureQuery}
     * definitions along with entity class names.
     */
    private static class ComprehensiveMetadataScanner extends ClassVisitor {

        private static final Set<String> JPA_CLASS_ANNOTATIONS = [
            'Ljakarta/persistence/Entity;',
            'Ljakarta/persistence/Embeddable;',
            'Ljakarta/persistence/MappedSuperclass;',
            'Ljakarta/persistence/Converter;',
            'Ljavax/persistence/Entity;',
            'Ljavax/persistence/Embeddable;',
            'Ljavax/persistence/MappedSuperclass;',
            'Ljavax/persistence/Converter;'
        ] as Set<String>

        /** Collected named query definitions keyed by query name. */
        private final Map<String, String> queries

        private final Map<String, String> queryDeclaringClasses

        /** Collected stored procedure definitions keyed by procedure annotation name. */
        private final Map<String, Map<String, Set<String>>> procedures

        private final Map<String, String> procedureDeclaringClasses

        /** Collected fully qualified entity class names discovered during the scan. */
        private final List<String> classes

        private String currentClassName

        /**
         * Creates a new scanner targeting ASM API version {@link Opcodes#ASM9}.
         *
         * @param queries    The mutable map to populate with discovered named queries.
         * @param procedures The mutable map to populate with discovered stored procedures.
         * @param classes    The mutable list to populate with discovered class names.
         */
        ComprehensiveMetadataScanner(Map<String, String> queries,
                                     Map<String, String> queryDeclaringClasses,
                                     Map<String, Map<String, Set<String>>> procedures,
                                     Map<String, String> procedureDeclaringClasses,
                                     List<String> classes) {
            super(Opcodes.ASM9)
            this.queries = queries
            this.queryDeclaringClasses = queryDeclaringClasses
            this.procedures = procedures
            this.procedureDeclaringClasses = procedureDeclaringClasses
            this.classes = classes
        }

        /** {@inheritDoc} */
        @Override
        void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            this.currentClassName = name ? name.replace('/', '.') : null
            super.visit(version, access, name, signature, superName, interfaces)
        }

        /** {@inheritDoc} */
        @Override
        AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            if (JPA_CLASS_ANNOTATIONS.contains(descriptor) && currentClassName) {
                classes.add(currentClassName)
            }
            if (descriptor in ['Ljakarta/persistence/NamedQuery;', 'Ljavax/persistence/NamedQuery;']) {
                return new NamedQueryDataExtractor(queries, queryDeclaringClasses, currentClassName)
            }
            if (descriptor in ['Ljakarta/persistence/NamedQueries;', 'Ljavax/persistence/NamedQueries;']) {
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    AnnotationVisitor visitArray(String arrayName) {
                        if (arrayName == 'value') {
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                AnnotationVisitor visitAnnotation(String unnamed, String nestedDesc) {
                                    return new NamedQueryDataExtractor(queries, queryDeclaringClasses, currentClassName)
                                }
                            }
                        }
                        return null
                    }
                }
            }
            if (descriptor in ['Ljakarta/persistence/NamedStoredProcedureQuery;', 'Ljavax/persistence/NamedStoredProcedureQuery;']) {
                return new StoredProcedureDataExtractor(procedures, procedureDeclaringClasses, currentClassName)
            }
            if (descriptor in ['Ljakarta/persistence/NamedStoredProcedureQueries;', 'Ljavax/persistence/NamedStoredProcedureQueries;']) {
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    AnnotationVisitor visitArray(String arrayName) {
                        if (arrayName == 'value') {
                            return new AnnotationVisitor(Opcodes.ASM9) {
                                @Override
                                AnnotationVisitor visitAnnotation(String unnamed, String nestedDesc) {
                                    return new StoredProcedureDataExtractor(procedures, procedureDeclaringClasses, currentClassName)
                                }
                            }
                        }
                        return null
                    }
                }
            }
            return null
        }

    }

    /**
     * ASM {@link AnnotationVisitor} that extracts the {@code name} and {@code query}
     * attributes from a single {@code @NamedQuery} annotation instance.
     */
    private static class NamedQueryDataExtractor extends AnnotationVisitor {

        /** The target map where the extracted query name and JPQL string are stored. */
        private final Map<String, String> registry

        private final Map<String, String> declaringClasses

        private final String declaringClassName

        /** The annotation's {@code name} attribute value. */
        private String name = ""

        /** The annotation's {@code query} attribute value (JPQL/HQL string). */
        private String query = ""

        /**
         * Creates a new extractor writing results into the given registry map.
         *
         * @param registry The mutable map to populate with the extracted query entry.
         */
        NamedQueryDataExtractor(Map<String, String> registry,
                                Map<String, String> declaringClasses,
                                String declaringClassName) {
            super(Opcodes.ASM9)
            this.registry = registry
            this.declaringClasses = declaringClasses
            this.declaringClassName = declaringClassName
        }

        /** {@inheritDoc} */
        @Override
        void visit(String name, Object value) {
            if (name == "name") this.name = value.toString()
            else if (name == "query") this.query = value.toString()
        }

        /** {@inheritDoc} */
        @Override
        void visitEnd() {
            if (name && query) {
                registry.put(name, query)
                if (declaringClassName) {
                    declaringClasses.put(name, declaringClassName)
                }
            }
        }

    }

    /**
     * ASM {@link AnnotationVisitor} that extracts the {@code name}, {@code procedureName},
     * and nested {@code parameters[].name} attributes from a single
     * {@code @NamedStoredProcedureQuery} annotation instance.
     */
    private static class StoredProcedureDataExtractor extends AnnotationVisitor {

        /** The target map where extracted procedure metadata is stored. */
        private final Map<String, Map<String, Set<String>>> registry

        private final Map<String, String> declaringClasses

        private final String declaringClassName

        /** The annotation's {@code name} attribute value. */
        private String name = ""

        /** The annotation's {@code procedureName} attribute value. */
        private String procedureName = ""

        /** Ordered set of parameter names extracted from the nested {@code parameters} array. */
        private Set<String> parameterNames = new TreeSet<>()

        /**
         * Creates a new extractor writing results into the given registry map.
         *
         * @param registry The mutable map to populate with the extracted procedure entry.
         */
        StoredProcedureDataExtractor(Map<String, Map<String, Set<String>>> registry,
                                     Map<String, String> declaringClasses,
                                     String declaringClassName) {
            super(Opcodes.ASM9)
            this.registry = registry
            this.declaringClasses = declaringClasses
            this.declaringClassName = declaringClassName
        }

        /** {@inheritDoc} */
        @Override
        void visit(String name, Object value) {
            if (name == "name") this.name = value.toString()
            else if (name == "procedureName") this.procedureName = value.toString()
        }

        /** {@inheritDoc} */
        @Override
        AnnotationVisitor visitArray(String name) {
            if (name == "parameters") {
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    AnnotationVisitor visitAnnotation(String unnamed, String descriptor) {
                        return new AnnotationVisitor(Opcodes.ASM9) {
                            @Override
                            void visit(String pName, Object pValue) {
                                if (pName == "name" && pValue) parameterNames.add(pValue.toString())
                            }
                        }
                    }
                }
            }
            return null
        }

        /** {@inheritDoc} */
        @Override
        void visitEnd() {
            if (name && procedureName) {
                registry.put(name, [(procedureName): parameterNames])
                if (declaringClassName) {
                    declaringClasses.put(name, declaringClassName)
                }
            }
        }

    }

    /**
     * Static helper that encapsulates ASM bytecode scanning and SPI-based
     * query/procedure validation logic.
     */
    private static class Helper {

        /**
         * Resolves the {@link NamedObjectParserFactory} SPI for the given JPA specification version.
         *
         * @param jpaVersion The JPA specification version string (e.g. {@code "3.0"}).
         * @return The resolved {@link NamedObjectParserFactory} instance.
         */
        private static NamedObjectParserFactory resolveParserFactory(String jpaVersion) {
            return PersistenceServiceResolver.resolvePersistenceServiceProvider(jpaVersion, NamedObjectParserFactory)
        }

        /**
         * Validates all discovered {@code @NamedQuery} definitions against the
         * ANTLR4-based JPQL/HQL parser and checks parameter naming conventions.
         *
         * @param log               The Gradle logger instance for reporting diagnostics.
         * @param parser            The SPI-loaded named object parser instance.
         * @param discoveredQueries The map of query name to JPQL/HQL string.
         * @param ignoreWarnings    Whether to suppress style warning diagnostics.
         * @param diagnostics       The mutable list collecting structured diagnostic entries.
         * @return An {@code int[]} array of {@code [errorCount, warningCount]}.
         */
        private static int[] validateDiscoveredQueries(Logger log,
                                                       NamedObjectParser parser,
                                                       Map<String, String> discoveredQueries,
                                                       Map<String, String> queryDeclaringClasses,
                                                       boolean ignoreWarnings,
                                                       List<Map<String, Object>> diagnostics,
                                                       Map<String, String> severityOverrides) {
            int errorCount = 0
            int warningCount = 0

            if (!discoveredQueries.isEmpty()) {
                log.lifecycle("⏳ Driving native ANTLR4 query semantic validation sweep...")
                discoveredQueries.each { String name, String queryString ->
                    String declaringClass = queryDeclaringClasses.get(name)
                    try {
                        NamedObjectDescriptor descriptor = parser.parseQuery(name, queryString)
                        log.lifecycle("   ✅ Query '${name}' passed semantic compilation checks.")

                        if (!ignoreWarnings && descriptor.namedParameters() != null) {
                            descriptor.namedParameters().each { String param ->
                                if (!isCamelCase(param)) {
                                    String msg = "Parameter ':${param}' breaks strict camelCase style conventions."
                                    String ruleId = 'JPA-Q002'
                                    String effectiveSeverity = LintSarifSupport.resolveEffectiveSeverity(ruleId, 'WARNING', severityOverrides)
                                    diagnostics.add([
                                        severity : effectiveSeverity,
                                        ruleId   : ruleId,
                                        className: declaringClass,
                                        target   : name,
                                        parameter: param,
                                        message  : msg
                                    ])
                                    if (effectiveSeverity == 'ERROR') {
                                        errorCount++
                                        log.error("      ❌ LINTER ERROR [${name}]: ${msg}")
                                    } else if (effectiveSeverity == 'WARNING') {
                                        warningCount++
                                        log.warn("      ⚠️ LINTER STYLE WARNING [${name}]: ${msg}")
                                    } else {
                                        log.info("      ℹ️ LINTER INFO [${name}]: ${msg}")
                                    }
                                }
                            }
                        }
                    } catch (Exception e) {
                        Throwable cause = e.getCause() ?: e
                        String msg = cause.getMessage() ?: cause.toString()
                        String ruleId = 'JPA-Q001'
                        String effectiveSeverity = LintSarifSupport.resolveEffectiveSeverity(ruleId, 'ERROR', severityOverrides)
                        diagnostics.add([
                            severity : effectiveSeverity,
                            ruleId   : ruleId,
                            className: declaringClass,
                            target   : name,
                            parameter: null,
                            message  : msg
                        ])
                        if (effectiveSeverity == 'ERROR') {
                            errorCount++
                            log.error("   ❌ LINT ERROR in Query [${name}]: ${msg}")
                        } else if (effectiveSeverity == 'WARNING') {
                            warningCount++
                            log.warn("   ⚠️ LINT WARNING in Query [${name}]: ${msg}")
                        } else {
                            log.info("   ℹ️ LINT INFO in Query [${name}]: ${msg}")
                        }
                    }
                }
            }

            return [errorCount, warningCount] as int[]
        }

        /**
         * Validates all discovered {@code @NamedStoredProcedureQuery} definitions
         * and checks parameter naming conventions against strict camelCase rules.
         *
         * @param log                  The Gradle logger instance for reporting diagnostics.
         * @param parser               The SPI-loaded named object parser instance.
         * @param discoveredProcedures The map of procedure annotation name to procedure metadata.
         * @param ignoreWarnings       Whether to suppress style warning diagnostics.
         * @param diagnostics          The mutable list collecting structured diagnostic entries.
         * @return An {@code int[]} array of {@code [errorCount, warningCount]}.
         */
        private static int[] validateDiscoveredStoredProcedures(Logger log,
                                                                NamedObjectParser parser,
                                                                Map<String, Map<String, Set<String>>> discoveredProcedures,
                                                                Map<String, String> procedureDeclaringClasses,
                                                                boolean ignoreWarnings,
                                                                List<Map<String, Object>> diagnostics,
                                                                Map<String, String> severityOverrides) {
            int errorCount = 0
            int warningCount = 0

            if (!discoveredProcedures.isEmpty()) {
                log.lifecycle("⏳ Running parameters governance lint checks over named stored procedures...")
                discoveredProcedures.each { String name, Map<String, Set<String>> procedureMap ->
                    String declaringClass = procedureDeclaringClasses.get(name)
                    procedureMap.each { String procedureName, Set<String> asmCapturedParams ->
                        try {
                            parser.parseStoredProcedure(name, procedureName, asmCapturedParams)
                            log.lifecycle("   ✅ Stored Procedure '${name}' [${procedureName}] metadata structural paths validated.")

                            Set<String> verifiedAsmParams = asmCapturedParams ?: ([] as Set<String>)
                            if (!ignoreWarnings && !verifiedAsmParams.isEmpty()) {
                                verifiedAsmParams.each { String param ->
                                    if (!isCamelCase(param)) {
                                        String msg = "Parameter ':${param}' breaks strict camelCase style conventions."
                                        String ruleId = 'JPA-Q002'
                                        String effectiveSeverity = LintSarifSupport.resolveEffectiveSeverity(ruleId, 'WARNING', severityOverrides)
                                        diagnostics.add([
                                            severity : effectiveSeverity,
                                            ruleId   : ruleId,
                                            className: declaringClass,
                                            target   : name,
                                            parameter: param,
                                            message  : msg
                                        ])
                                        if (effectiveSeverity == 'ERROR') {
                                            errorCount++
                                            log.error("      ❌ LINTER ERROR [${name}]: ${msg}")
                                        } else if (effectiveSeverity == 'WARNING') {
                                            warningCount++
                                            log.warn("      ⚠️ LINTER STYLE WARNING [${name}]: ${msg}")
                                        } else {
                                            log.info("      ℹ️ LINTER INFO [${name}]: ${msg}")
                                        }
                                    }
                                }
                            }
                        } catch (Exception e) {
                            String msg = e.getMessage() ?: e.toString()
                            String ruleId = 'JPA-Q001'
                            String effectiveSeverity = LintSarifSupport.resolveEffectiveSeverity(ruleId, 'ERROR', severityOverrides)
                            diagnostics.add([
                                severity : effectiveSeverity,
                                ruleId   : ruleId,
                                className: declaringClass,
                                target   : name,
                                parameter: null,
                                message  : msg
                            ])
                            if (effectiveSeverity == 'ERROR') {
                                errorCount++
                                log.error("   ❌ LINT ERROR in Stored Procedure [${name}]: ${msg}")
                            } else if (effectiveSeverity == 'WARNING') {
                                warningCount++
                                log.warn("   ⚠️ LINT WARNING in Stored Procedure [${name}]: ${msg}")
                            } else {
                                log.info("   ℹ️ LINT INFO in Stored Procedure [${name}]: ${msg}")
                            }
                        }
                    }
                }
            }

            return [errorCount, warningCount] as int[]
        }

        /**
         * Scans a single compiled class file using ASM, collecting named query
         * and stored procedure annotations plus the class name.
         *
         * @param log        The Gradle logger instance for reporting warnings.
         * @param classFile  The {@code .class} file to scan.
         * @param queries    The mutable map to populate with discovered named queries.
         * @param procedures The mutable map to populate with discovered stored procedures.
         * @param classes    The mutable list to populate with discovered class names.
         */
        private static void sweepClassFile(Logger log,
                                           File classFile,
                                           Map<String, String> queries,
                                           Map<String, String> queryDeclaringClasses,
                                           Map<String, Map<String, Set<String>>> procedures,
                                           Map<String, String> procedureDeclaringClasses,
                                           List<String> classes) {
            classFile.withInputStream { is ->
                try {
                    ClassReader reader = new ClassReader(is)
                    reader.accept(new ComprehensiveMetadataScanner(queries, queryDeclaringClasses, procedures, procedureDeclaringClasses, classes),
                        ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES)
                } catch (Exception e) {
                    log.warn("⚠️ Warning: Failed to sweep class file metrics for ${classFile.name}: ${e.message}")
                }
            }
        }

        /**
         * Checks whether a parameter name conforms to strict camelCase conventions.
         *
         * @param paramName The parameter token string to validate.
         * @return {@code true} if the parameter name matches camelCase; {@code false} otherwise.
         */
        private static boolean isCamelCase(String paramName) {
            return paramName ==~ /^[a-z][a-zA-Z0-9]*$/
        }

    }

}
