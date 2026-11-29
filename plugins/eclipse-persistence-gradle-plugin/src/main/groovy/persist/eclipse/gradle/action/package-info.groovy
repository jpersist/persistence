/**
 * Gradle action implementations for EclipseLink compile-time bytecode weaving.
 * <p>
 * This package provides post-compilation {@link org.gradle.api.Action} implementations
 * attached to {@code compileJava.doLast} that execute EclipseLink's {@code StaticWeave}
 * command-line tool in an isolated JVM process to perform in-place bytecode manipulation.
 * </p>
 * <ul>
 *     <li>{@link persist.eclipse.gradle.action.EclipseWeaveAction} &mdash;
 *         Executes in-place static weaving for EclipseLink JPA entities, staging
 *         resources and referenced JAR dependencies into a temporary sandbox.</li>
 * </ul>
 *
 * @since 1.9.2
 */
package persist.eclipse.gradle.action
