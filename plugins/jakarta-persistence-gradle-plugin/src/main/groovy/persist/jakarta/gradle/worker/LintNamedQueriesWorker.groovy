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


import persist.jakarta.gradle.util.PersistenceServiceResolver
import persistence.tools.LintDiagnostic
import persistence.tools.LintSeverity
import persistence.tools.spi.NamedQueryLinterFactory

/**
 * Isolated {@link org.gradle.workers.WorkAction} that executes {@link persistence.tools.NamedQueryLinter}
 * rules over discovered JPA entity classes inside an isolated ClassLoader or JPMS worker process.
 *
 * @since 1.6.0
 * @see persist.jakarta.gradle.task.LintNamedQueries
 */
abstract class LintNamedQueriesWorker extends AbstractLintWorker {

    @Override
    protected List<LintDiagnostic> lintEntities(String jpaVersion,
                                                List<String> entityClasses,
                                                Map<String, String> settings,
                                                Map<String, LintSeverity> severityOverrides) {
        def factory = PersistenceServiceResolver.resolvePersistenceServiceProvider(jpaVersion, NamedQueryLinterFactory)
        def linter = factory.newNamedQueryLinter(entityClasses, settings)
        return linter.lint(severityOverrides)
    }

    @Override
    protected String getStartMessage(int entityCount) {
        return "🔍 Auditing named queries and stored procedures across ${entityCount} JPA entity classes..."
    }

    @Override
    protected String getFailureMessage() {
        return "JPersist Named Query Linter failed during initialization or analysis."
    }

}
