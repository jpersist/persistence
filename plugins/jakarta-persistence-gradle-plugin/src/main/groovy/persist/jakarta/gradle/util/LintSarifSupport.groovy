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
     * Resolves the effective severity string ({@code "ERROR"}, {@code "WARNING"}, {@code "INFO"}, or {@code "OFF"})
     * for a diagnostic rule by checking {@code severityOverrides} (case-insensitive key match)
     * and falling back to {@code defaultSeverity}.
     *
     * @param ruleId            The diagnostic rule identifier (e.g., {@code "JPA006"}).
     * @param defaultSeverity   The default severity emitted by the linter SPI.
     * @param severityOverrides Map of rule IDs to overridden severity levels.
     * @return The normalized uppercase severity ({@code "ERROR"}, {@code "WARNING"}, {@code "INFO"}, or {@code "OFF"}).
     */
    static String resolveEffectiveSeverity(String ruleId,
                                           String defaultSeverity,
                                           Map<String, String> severityOverrides) {
        if (ruleId != null && severityOverrides != null && !severityOverrides.isEmpty()) {
            String rawOverride = severityOverrides.find { key, val ->
                key != null && key.trim().equalsIgnoreCase(ruleId.trim())
            }?.value
            if (rawOverride != null && !rawOverride.trim().isEmpty()) {
                return normalizeSeverity(rawOverride)
            }
        }
        return normalizeSeverity(defaultSeverity)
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
     * Writes a deterministic SARIF 2.1.0 report file from normalized diagnostic map entries.
     * <p>
     * The writer uses these fields from each entry in {@code diagnostics}:
     * {@code severity} ({@code ERROR}/{@code WARNING}/{@code INFO}),
     * {@code ruleId}, {@code className}, optional {@code attributeName} or {@code target},
     * and {@code message}.
     * </p>
     *
     * @param sarifFile   The destination {@code .sarif} file to write.
     * @param toolName    The logical SARIF driver name (e.g., {@code "JPersist EntityModelLinter"}).
     * @param diagnostics The list of normalized diagnostic maps.
     */
    static void writeSarifReport(File sarifFile, String toolName, List<Map<String, Object>> diagnostics) {
        sarifFile.parentFile?.mkdirs()

        Map<String, Map<String, Object>> rulesById = new LinkedHashMap<>()
        List<Map<String, Object>> results = []

        diagnostics.each { Map<String, Object> diag ->
            String ruleId = (diag.ruleId ?: 'JPA_LINT').toString()
            String severity = normalizeSeverity(diag.severity?.toString())
            String sarifLevel = toSarifLevel(severity)
            String messageText = (diag.message ?: '').toString()
            String className = (diag.className ?: '').toString()
            String memberName = (diag.attributeName ?: diag.target ?: '').toString()

            rulesById.computeIfAbsent(ruleId) {
                [
                    id              : ruleId,
                    shortDescription: [text: "JPersist JPA Lint Rule ${ruleId}".toString()],
                    defaultConfiguration: [level: sarifLevel]
                ]
            }

            String relativeSourceUri = className
                ? "${className.replace('.', '/')}.java"
                : 'unknown'
            String logicalFqn = memberName ? "${className}#${memberName}" : className

            Map<String, Object> location = [
                physicalLocation: [
                    artifactLocation: [
                        uri      : relativeSourceUri,
                        uriBaseId: '%SRCROOT%'
                    ],
                    region: [
                        startLine: 1
                    ]
                ]
            ]

            if (logicalFqn) {
                location.put('logicalLocations', [
                    [
                        fullyQualifiedName: logicalFqn,
                        kind              : memberName ? 'member' : 'type'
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

}
