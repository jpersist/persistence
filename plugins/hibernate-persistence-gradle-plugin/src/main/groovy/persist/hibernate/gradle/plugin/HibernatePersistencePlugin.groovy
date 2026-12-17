package persist.hibernate.gradle.plugin

import org.gradle.api.Plugin
import org.gradle.api.Project
import persist.hibernate.gradle.extension.HibernateExtension
import persist.jakarta.gradle.plugin.JakartaPersistencePlugin

/**
 * An aggregate utility plugin that configures a complete, modern corporate-standard Hibernate
 * persistence pipeline out-of-the-box.
 * <p>
 * Applying this single identifier macro shortcut ({@code io.github.jpersist.hibernate-persistence})
 * automatically applies and synchronizes:
 * </p>
 * <ul>
 *     <li>{@link JakartaPersistencePlugin} — {@code persistence.xml} descriptor generation/merging,
 *         schema validation, offline DDL export, GraalVM native-image metadata, and static linting.</li>
 *     <li>{@link HibernateJpamodelgenPlugin} — Jakarta Persistence ({@code Entity_}) and Jakarta Data
 *         ({@code _Entity} / {@code @Repository}) static metamodel annotation processing.</li>
 *     <li>{@link HibernateEnhancementPlugin} — isolated compile-time entity bytecode enhancement.</li>
 * </ul>
 *
 * @see HibernateExtension
 * @see HibernateJpamodelgenPlugin
 * @see HibernateEnhancementPlugin
 */
class HibernatePersistencePlugin implements Plugin<Project> {

    /** Top-level DSL extension name ({@code hibernate { ... }}). */
    static final String EXTENSION_NAME = 'hibernate'

    /**
     * Applies the Jakarta Persistence, Hibernate Jpamodelgen, and Hibernate Enhancement
     * plugins to the target project.
     *
     * @param project The target Gradle project.
     */
    @Override
    void apply(Project project) {
        project.plugins.apply(JakartaPersistencePlugin)
        project.plugins.apply(HibernateJpamodelgenPlugin)
        project.plugins.apply(HibernateEnhancementPlugin)
    }

    /**
     * Idempotently retrieves the existing {@code hibernate} extension on the target project
     * or registers a new {@link HibernateExtension} instance if none exists yet.
     * <p>
     * Shared across {@link HibernatePersistencePlugin}, {@link HibernateJpamodelgenPlugin},
     * and {@link HibernateEnhancementPlugin} so plugins can be applied in any order without
     * duplicate extension registration conflicts.
     * </p>
     *
     * @param project The target Gradle project.
     * @return The shared {@link HibernateExtension} instance registered on the project.
     * @since 1.13.0
     */
    static HibernateExtension findOrCreateExtension(Project project) {
        return project.extensions.findByType(HibernateExtension)
            ?: project.extensions.create(EXTENSION_NAME, HibernateExtension)
    }

}
