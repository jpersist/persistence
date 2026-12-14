package persist.jakarta.gradle.task

import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.TaskAction
import persist.jakarta.gradle.worker.LintNamedQueriesWorker

/**
 * Executes a static, compile-time AST verification loop over all @NamedQuery definitions
 * discovered inside the compiled source set output directories.
 *
 * @since 1.6.0
 */
@CacheableTask
abstract class LintNamedQueries extends AbstractLintTask {

    /**
     * Executes the named query lint analysis over all compiled classes in the source set
     * to ensure complete cross-entity metamodel resolution, then writes a deterministic JSON report.
     */
    @TaskAction
    void lint() {
        executeLintWorker(LintNamedQueriesWorker)
    }

}
