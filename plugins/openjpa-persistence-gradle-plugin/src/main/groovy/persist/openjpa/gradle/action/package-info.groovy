/**
 * Gradle action implementations for Apache OpenJPA compile-time bytecode enhancement.
 * <p>
 * This package provides post-compilation {@link org.gradle.api.Action} implementations
 * attached to {@code compileJava.doLast} that execute OpenJPA's {@code PCEnhancer}
 * tool in an isolated JVM process to perform in-place bytecode manipulation.
 * </p>
 * <ul>
 *     <li>{@link persist.openjpa.gradle.action.OpenJPAEnhanceAction} &mdash;
 *         Executes in-place bytecode enhancement for OpenJPA JPA entities.</li>
 * </ul>
 *
 * @since 1.9.2
 */
package persist.openjpa.gradle.action
