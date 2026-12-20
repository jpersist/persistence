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

package persist.jakarta.gradle.util

import groovy.json.JsonOutput

/**
 * Shared utility for normalizing per-rule severity overrides and serializing
 * static lint diagnostics into SARIF 2.1.0 format for GitHub Code Scanning
 * and IDE integration. The lint worker filters {@code OFF} diagnostics before
 * they reach SARIF serialization.
 *
 * @since 1.12.0
 */
final class LintSarifSupport {

    private static final String SARIF_SCHEMA = 'https://json.schemastore.org/sarif-2.1.0.json'
    private static final String SARIF_VERSION = '2.1.0'

    private LintSarifSupport() {
    }

    /**
     * Normalizes user or SPI severity tokens into canonical {@code ERROR}, {@code WARNING}, {@code INFO}, or {@code OFF}.
     *
     * @param rawSeverity The input severity string.
     * @return Canonical uppercase severity token.
     */
    static String normalizeSeverity(String rawSeverity) {
        if (rawSeverity == null) {
            return 'WARNING'
        }
        String upper = rawSeverity.trim().toUpperCase(Locale.ROOT)
        return switch (upper) {
            case 'ERROR' -> 'ERROR'
            case 'WARNING', 'WARN' -> 'WARNING'
            case 'INFO', 'NOTE' -> 'INFO'
            case 'OFF' -> 'OFF'
            default -> 'WARNING'
        }
    }

    /**
     * Maps canonical JPersist severity tokens to SARIF 2.1.0 result levels
     * ({@code "error"}, {@code "warning"}, or {@code "note"}). Since SARIF
     * has no {@code OFF} level, callers must filter that severity before mapping.
     *
     * @param canonicalSeverity Canonical severity ({@code "ERROR"}, {@code "WARNING"}, or {@code "INFO"}).
     * @return The SARIF 2.1.0 level string.
     */
    static String toSarifLevel(String canonicalSeverity) {
        return switch (normalizeSeverity(canonicalSeverity)) {
            case 'ERROR' -> 'error'
            case 'INFO' -> 'note'
            default -> 'warning'
        }
    }

    /**
     * Writes a deterministic SARIF 2.1.0 report file from normalized diagnostic map entries,
     * resolving physical source URIs relative to {@code %SRCROOT%} using {@code sourceRoots}
     * and exact 1-based start lines via {@link ClassLineNumberResolver}.
     *
     * @param sarifFile     The destination {@code .sarif} file to write.
     * @param toolName      The logical SARIF driver name (e.g., {@code "JPersist EntityModelLinter"}).
     * @param diagnostics   The list of normalized diagnostic maps.
     * @param sourceRoots   Root-project-relative source directory paths (e.g., {@code ["subproject/src/main/java"]}).
     * @param rootDirectory Optional root project directory used to disambiguate multiple source roots on disk.
     * @param bytecodeLines Map of compiled class names to {@link ClassLineNumberResolver.ClassLineInfo} metadata.
     * @since 1.12.0
     */
    static void writeSarifReport(File sarifFile,
                                 String toolName,
                                 List<Map<String, Object>> diagnostics,
                                 List<String> sourceRoots,
                                 File rootDirectory,
                                 Map<String, ClassLineNumberResolver.ClassLineInfo> bytecodeLines) {
        sarifFile.parentFile?.mkdirs()

        Map<String, Map<String, Object>> rulesById = new LinkedHashMap<>()
        List<Map<String, Object>> results = []

        diagnostics.each { Map<String, Object> diag ->
            String ruleId = (diag.ruleId ?: 'JPA_LINT').toString()
            String severity = normalizeSeverity(diag.severity?.toString())
            String sarifLevel = toSarifLevel(severity)
            String messageText = (diag.message ?: '').toString()
            String className = (diag.className ?: '').toString()
            String subjectType = (diag.subjectType ?: '').toString()
            String memberName = (diag.subjectName ?: diag.attributeName ?: diag.target ?: '').toString()
            boolean isMemberLocation = !memberName.isEmpty() && subjectType != 'ENTITY'

            rulesById.computeIfAbsent(ruleId) {
                [
                    id                  : ruleId,
                    shortDescription    : [text: "JPersist JPA Lint Rule ${ruleId}".toString()],
                    defaultConfiguration: [level: sarifLevel]
                ]
            }

            String packageRelativeUri = className
                ? "${className.replace('.', '/')}.java"
                : 'unknown'
            String relativeSourceUri = resolveSourceUri(packageRelativeUri, sourceRoots, rootDirectory)
            File resolvedSourceFile = (rootDirectory != null && relativeSourceUri != 'unknown')
                ? new File(rootDirectory, relativeSourceUri)
                : null
            ClassLineNumberResolver.SourceRegion sourceRegion = ClassLineNumberResolver.resolveRegion(
                className,
                subjectType,
                memberName,
                isMemberLocation,
                bytecodeLines,
                resolvedSourceFile
            )
            String logicalFqn = isMemberLocation ? "${className}#${memberName}" : className

            Map<String, Object> regionMap = [
                startLine  : sourceRegion.startLine,
                startColumn: sourceRegion.startColumn
            ]
            if (sourceRegion.endColumn != null) {
                regionMap.put('endColumn', sourceRegion.endColumn)
            }

            Map<String, Object> location = [
                physicalLocation: [
                    artifactLocation: [
                        uri      : relativeSourceUri,
                        uriBaseId: '%SRCROOT%'
                    ],
                    region: regionMap
                ]
            ]

            if (logicalFqn) {
                location.put('logicalLocations', [
                    [
                        fullyQualifiedName: logicalFqn,
                        kind              : isMemberLocation ? 'member' : 'type'
                    ]
                ])
            }

            results.add([
                ruleId   : ruleId,
                level    : sarifLevel,
                message  : [text: messageText],
                locations: [location]
            ])
        }

        Map<String, Object> sarifRoot = [
            '$schema': SARIF_SCHEMA,
            version  : SARIF_VERSION,
            runs     : [
                [
                    tool   : [
                        driver: [
                            name          : toolName,
                            informationUri: 'https://jpersist.org',
                            rules         : new ArrayList<>(rulesById.values())
                        ]
                    ],
                    results: results
                ]
            ]
        ]

        sarifFile.setText(JsonOutput.prettyPrint(JsonOutput.toJson(sarifRoot)), 'UTF-8')
    }

    /**
     * Resolves a package-relative Java source URI (e.g., {@code "com/example/Order.java"})
     * against the configured root-relative {@code sourceRoots}, verifying physical file
     * existence under {@code rootDirectory} when multiple source roots are present.
     *
     * @param packageRelativeUri The package-relative Java source path (or {@code "unknown"}).
     * @param sourceRoots        Root-project-relative source directory paths.
     * @param rootDirectory      Optional root project directory used to disambiguate source roots.
     * @return The resolved root-relative source URI, or {@code packageRelativeUri} if no source root applies.
     */
    private static String resolveSourceUri(String packageRelativeUri,
                                           List<String> sourceRoots,
                                           File rootDirectory) {
        if (packageRelativeUri == 'unknown' || sourceRoots == null || sourceRoots.isEmpty()) {
            return packageRelativeUri
        }
        if (rootDirectory != null) {
            String matchedRoot = sourceRoots.find { String rootPrefix ->
                new File(rootDirectory, "${rootPrefix}/${packageRelativeUri}").exists()
            }
            if (matchedRoot != null) {
                return "${matchedRoot}/${packageRelativeUri}"
            }
        }
        return "${sourceRoots[0]}/${packageRelativeUri}"
    }

}
