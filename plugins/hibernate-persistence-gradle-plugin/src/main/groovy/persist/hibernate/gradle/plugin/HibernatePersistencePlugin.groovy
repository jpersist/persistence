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

}
