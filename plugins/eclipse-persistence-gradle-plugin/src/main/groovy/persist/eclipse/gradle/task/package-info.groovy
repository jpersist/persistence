/**
 * Custom Gradle task implementations for EclipseLink build-time processing.
 * <p>
 * This package contains the task classes that perform the actual bytecode
 * transformation work orchestrated by the EclipseLink plugins.
 * </p>
 * <ul>
 *     <li>{@link persist.eclipse.gradle.task.EclipseWeaveTask} &mdash;
 *         Executes the EclipseLink {@code StaticWeave} command-line processor
 *         in an isolated JVM process, transforming compiled entity classes to
 *         support lazy loading, fetch graph optimizations, and inline dirty
 *         tracking at the bytecode level.
 *         <em>Deprecated since 1.9.2: Replaced by
 *         {@link persist.eclipse.gradle.action.EclipseWeaveAction}.</em></li>
 * </ul>
 *
 * @since 1.0.0
 * @see persist.eclipse.gradle.action.EclipseWeaveAction
 */
package persist.eclipse.gradle.task
