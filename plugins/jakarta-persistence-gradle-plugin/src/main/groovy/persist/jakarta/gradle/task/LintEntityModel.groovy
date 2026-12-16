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

package persist.jakarta.gradle.task

import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.TaskAction
import persist.jakarta.gradle.worker.EntityModelLintWorker

/**
 * Cacheable Gradle task that inspects compiled JPA entity classes via {@link persistence.tools.EntityModelLinter}
 * to detect mapping, structural, and performance anti-patterns at build time.
 *
 * @since 1.10.0
 */
@CacheableTask
abstract class LintEntityModel extends AbstractLintTask {

    /**
     * Executes the entity model lint analysis by submitting an {@link EntityModelLintWorker}
     * action to an isolated worker queue configured for JPMS or standard classloader isolation.
     * <p>
     * If no entity classes are discovered, execution is skipped cleanly.
     * </p>
     */
    @TaskAction
    void lintModel() {
        executeLintWorker(EntityModelLintWorker)
    }

}
