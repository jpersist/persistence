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

package persist.jakarta.gradle.action

import org.gradle.api.Action
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Optional
import persist.jakarta.gradle.task.GeneratePersistenceDDL

/**
 * Post-task action that applies optional delimiter formatting and a header comment
 * to the SQL script after the isolated DDL export worker has completed.
 *
 * @since 1.12.0
 */
abstract class PersistenceDDLPostProcessAction implements Action<GeneratePersistenceDDL> {

    /**
     * Optional SQL statement delimiter applied to generated DDL statements.
     *
     * @return The lazy property tracking the SQL statement delimiter.
     * @since 1.12.0
     */
    @Optional
    @Input
    abstract Property<String> getDelimiter()

    /**
     * Optional SQL header comment prepended to the generated DDL file.
     *
     * @return The lazy property tracking the SQL header comment.
     * @since 1.12.0
     */
    @Optional
    @Input
    abstract Property<String> getHeaderComment()

    @Override
    void execute(GeneratePersistenceDDL task) {
        postProcessDDLScript(
            task.outputFile.get().asFile,
            delimiter.orNull,
            headerComment.orNull
        )
    }

    /**
     * Applies optional custom SQL statement delimiter formatting and prepends
     * an optional SQL header comment to the generated DDL script file.
     *
     * @param destinationFile The generated SQL script file.
     * @param customDelimiter Optional custom delimiter (e.g., {@code ";"}, {@code "/"}, {@code "GO"}).
     * @param headerComment   Optional header comment text.
     * @since 1.12.0
     */
    private static void postProcessDDLScript(File destinationFile, String customDelimiter, String headerComment) {
        if (!destinationFile.exists()) {
            return
        }

        boolean hasCustomDelimiter = customDelimiter != null && !customDelimiter.trim().isEmpty()
        boolean hasHeader = headerComment != null && !headerComment.trim().isEmpty()
        if (!hasCustomDelimiter && !hasHeader) {
            return
        }

        String content = destinationFile.getText('UTF-8')

        if (hasCustomDelimiter) {
            String trimmedDelimiter = customDelimiter.trim()
            if (trimmedDelimiter == '/' || trimmedDelimiter.equalsIgnoreCase('GO')) {
                content = content.replaceAll(/(?m);\s*$/, "\n${trimmedDelimiter}")
            } else if (trimmedDelimiter != ';') {
                content = content.replaceAll(/(?m);\s*$/, trimmedDelimiter)
            }
        }

        if (hasHeader) {
            String formattedHeader = headerComment.readLines().collect { String line ->
                String trimmedLine = line.trim()
                if (trimmedLine.isEmpty()) {
                    return '--'
                }
                if (trimmedLine.startsWith('--') || trimmedLine.startsWith('/*')) {
                    return trimmedLine
                }
                return "-- ${trimmedLine}"
            }.join('\n')

            content = "${formattedHeader}\n\n${content.stripLeading()}"
        }

        destinationFile.setText(content, 'UTF-8')
    }

}
