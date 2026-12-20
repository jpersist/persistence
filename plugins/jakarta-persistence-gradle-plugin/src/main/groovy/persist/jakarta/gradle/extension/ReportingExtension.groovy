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

package persist.jakarta.gradle.extension

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property

import javax.inject.Inject

/**
 * Nested DSL extension configuring consolidated HTML and Markdown persistence
 * summary report generation for a single Java source set ({@code persistence.<sourceSet>.reporting}).
 *
 * @since 1.13.0
 */
abstract class ReportingExtension {

    /**
     * Controls whether the consolidated persistence summary report task is enabled.
     * <p>Defaults to {@code true}.</p>
     *
     * @return The lazy property tracking report task activation.
     */
    abstract Property<Boolean> getEnabled()

    /**
     * Controls whether the self-contained HTML summary report ({@code index.html}) is generated.
     * <p>Defaults to {@code true}.</p>
     *
     * @return The lazy property tracking HTML report generation.
     */
    abstract Property<Boolean> getHtmlEnabled()

    /**
     * Controls whether the GitHub Actions step-summary-ready Markdown report ({@code summary.md}) is generated.
     * <p>Defaults to {@code true}.</p>
     *
     * @return The lazy property tracking Markdown report generation.
     */
    abstract Property<Boolean> getMarkdownEnabled()

    /**
     * Destination directory where {@code index.html} and {@code summary.md} are written.
     * <p>
     * Defaults to {@code build/reports/persistence} for the {@code main} source set, and
     * {@code build/reports/persistence/<sourceSet>} for secondary source sets.
     * </p>
     *
     * @return The lazy directory property tracking the report output directory.
     */
    abstract DirectoryProperty getOutputDir()

    /**
     * Creates a new {@code ReportingExtension} instance with default conventions.
     */
    @Inject
    ReportingExtension() {
        this.enabled.convention(true)
        this.htmlEnabled.convention(true)
        this.markdownEnabled.convention(true)
    }

}
