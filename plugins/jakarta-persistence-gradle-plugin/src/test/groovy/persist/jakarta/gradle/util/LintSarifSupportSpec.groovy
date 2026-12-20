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

import groovy.json.JsonSlurper
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.file.Path

class LintSarifSupportSpec extends Specification {

    @TempDir
    Path tempDir

    def "should normalize severity tokens and map to SARIF levels accurately"() {
        expect:
        LintSarifSupport.normalizeSeverity(null) == "WARNING"
        LintSarifSupport.normalizeSeverity("error") == "ERROR"
        LintSarifSupport.normalizeSeverity("warn") == "WARNING"
        LintSarifSupport.normalizeSeverity("note") == "INFO"
        LintSarifSupport.normalizeSeverity("info") == "INFO"
        LintSarifSupport.normalizeSeverity("off") == "OFF"
        LintSarifSupport.normalizeSeverity("custom") == "WARNING"

        LintSarifSupport.toSarifLevel("ERROR") == "error"
        LintSarifSupport.toSarifLevel("WARNING") == "warning"
        LintSarifSupport.toSarifLevel("INFO") == "note"
    }

    def "should write SARIF 2.1.0 report resolving multi-module source roots, regions, and logical locations"() {
        given: "a multi-module root with two source roots and a matching entity file in the second root"
        File rootDir = tempDir.toFile()
        File secondSrcDir = new File(rootDir, "module-b/src/main/java/com/example")
        secondSrcDir.mkdirs()
        new File(secondSrcDir, "Order.java").text = [
            "package com.example;",
            "public class Order {",
            "    private String code;",
            "}"
        ].join("\n")

        File sarifFile = new File(rootDir, "build/reports/lint.sarif")
        List<Map<String, Object>> diagnostics = [
            [
                severity   : "ERROR",
                ruleId     : "JPA001",
                className  : "com.example.Order",
                subjectType: "ENTITY",
                subjectName: "Order",
                message    : "Entity must have no-arg constructor"
            ],
            [
                severity   : "INFO",
                ruleId     : "JPA005",
                className  : "com.example.Order",
                subjectType: "ATTRIBUTE",
                subjectName: "code",
                message    : "Attribute info diagnostic"
            ],
            [
                severity: "WARNING",
                ruleId  : "JPA999",
                message : "Diagnostic without className"
            ]
        ]

        when: "writing the SARIF report"
        LintSarifSupport.writeSarifReport(
            sarifFile,
            "JPersist TestLinter",
            diagnostics,
            ["module-a/src/main/java", "module-b/src/main/java"],
            rootDir,
            [:]
        )

        then: "SARIF 2.1.0 output contains matched source URIs, startLine/startColumn/endColumn, and logicalLocations"
        sarifFile.exists()
        def sarif = new JsonSlurper().parse(sarifFile)
        sarif.version == "2.1.0"
        sarif.runs[0].tool.driver.name == "JPersist TestLinter"
        sarif.runs[0].results.size() == 3

        def first = sarif.runs[0].results[0]
        first.level == "error"
        first.locations[0].physicalLocation.artifactLocation.uri == "module-b/src/main/java/com/example/Order.java"
        first.locations[0].physicalLocation.region.startLine == 2
        first.locations[0].physicalLocation.region.startColumn == 1
        first.locations[0].physicalLocation.region.endColumn == 21
        first.locations[0].logicalLocations[0].fullyQualifiedName == "com.example.Order"
        first.locations[0].logicalLocations[0].kind == "type"

        def second = sarif.runs[0].results[1]
        second.level == "note"
        second.locations[0].physicalLocation.region.startLine == 3
        second.locations[0].physicalLocation.region.startColumn == 5
        second.locations[0].logicalLocations[0].fullyQualifiedName == "com.example.Order#code"
        second.locations[0].logicalLocations[0].kind == "member"

        def third = sarif.runs[0].results[2]
        third.locations[0].physicalLocation.artifactLocation.uri == "unknown"
        third.locations[0].physicalLocation.region.startLine == 1
        third.locations[0].physicalLocation.region.startColumn == 1
        third.locations[0].physicalLocation.region.endColumn == null
    }

}
