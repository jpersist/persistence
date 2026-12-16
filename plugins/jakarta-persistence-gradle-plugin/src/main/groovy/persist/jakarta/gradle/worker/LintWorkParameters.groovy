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

package persist.jakarta.gradle.worker

import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.workers.WorkParameters

interface LintWorkParameters extends WorkParameters {

    /**
     * The name of the calling Gradle task.
     *
     * @return The property tracking the task name.
     */
    Property<String> getTaskName()

    /**
     * The JPA specification version for provider resolution.
     *
     * @return The property tracking the JPA specification version.
     */
    Property<String> getJpaVersion()

    /**
     * Whether sub-critical style warnings should be suppressed.
     *
     * @return The property tracking the warning suppression strategy.
     */
    Property<Boolean> getIgnoreWarnings()

    /**
     * Optional allow-list of named-query and entity model rule IDs to enforce.
     *
     * @return The set property tracking included lint rule IDs.
     */
    SetProperty<String> getIncludedRules()

    /**
     * Optional set of rule IDs to suppress during named-query and entity model linting.
     *
     * @return The set property tracking excluded lint rule IDs.
     */
    SetProperty<String> getExcludedRules()

    /**
     * The list of discovered JPA entity class names to inspect.
     *
     * @return The list property tracking discovered entity class names.
     */
    ListProperty<String> getDiscoveredEntityClasses()

    /**
     * Optional list of external JPA managed class names discovered from {@code jarFile}
     * dependencies so cross-module entity associations resolve cleanly during linting.
     *
     * @return The lazy list property tracking referenced external entity class names.
     */
    ListProperty<String> getReferencedEntityClasses()

    /**
     * Vendor-specific settings forwarded to the SPI-loaded
     * {@link persistence.tools.spi.EntityModelLinterFactory} or
     * {@link persistence.tools.spi.NamedQueryLinterFactory}, according to the worker type.
     *
     * @return The map property tracking custom linter provider settings.
     */
    MapProperty<String, Object> getSettings()

    /**
     * Per-rule severity overrides keyed by rule identifier.
     *
     * @return The map property tracking per-rule severity overrides.
     */
    MapProperty<String, String> getSeverityOverrides()

    /**
     * The destination file where the structured JSON diagnostic report is written.
     *
     * @return The file property tracking the JSON report output location.
     */
    RegularFileProperty getLintReportFile()

}
