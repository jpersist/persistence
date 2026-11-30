/**
 * Gradle action implementations for Hibernate compile-time bytecode enhancement.
 * <p>
 * This package provides post-compilation {@link org.gradle.api.Action} implementations
 * attached to {@code compileJava.doLast} that dispatch bytecode enhancement work to
 * {@link persist.hibernate.gradle.worker.EnhancementWorker} via Gradle's
 * {@link org.gradle.workers.WorkerExecutor} to perform in-place bytecode manipulation.
 * </p>
 * <ul>
 *     <li>{@link persist.hibernate.gradle.action.HibernateEnhanceAction} &mdash;
 *         Executes in-place Hibernate bytecode enhancement directly within the
 *         compilation destination directory.</li>
 * </ul>
 *
 * @since 1.9.2
 */
package persist.hibernate.gradle.action
