package persist.jakarta.gradle.task

import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.TaskAction
import persist.jakarta.gradle.worker.LintNamedQueriesWorker

/**
 * Cacheable Gradle task that performs static compile-time validation of JPA
 * {@code @NamedQuery} and {@code @NamedStoredProcedureQuery} definitions through
 * an isolated linter worker and the shared {@link AbstractLintTask} pipeline.
 *
 * @since 1.6.0
 */
@CacheableTask
abstract class LintNamedQueries extends AbstractLintTask {

    /**
     * Executes the named query lint analysis over the discovered entity classes.
     * The shared worker pipeline writes the deterministic JSON report; attached
     * plugin actions handle optional SARIF conversion and the failure check.
     */
    @TaskAction
    void lint() {
        executeLintWorker(LintNamedQueriesWorker)
    }

}
