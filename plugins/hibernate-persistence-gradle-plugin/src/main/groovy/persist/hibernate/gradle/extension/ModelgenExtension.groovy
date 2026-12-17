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

package persist.hibernate.gradle.extension

import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property

import javax.inject.Inject

/**
 * Configuration options for Hibernate's compile-time static metamodel annotation processor
 * ({@code hibernate { modelgen { ... } }}).
 * <p>
 * This extension exposes lazy {@link Property} flags that translate into standard Hibernate
 * annotation processor compiler arguments ({@code -A...}) for both Jakarta Persistence
 * ({@code Entity_}) and Jakarta Data ({@code _Entity} and {@code @Repository}) generation.
 * </p>
 * <p>
 * Example configuration block inside a build script:
 * <pre>
 * hibernate {
 *     modelgen {
 *         suppressJakartaData = false
 *         addGeneratedAnnotation = false
 *         addGenerationDate = false
 *         processorArtifact = 'org.hibernate.orm:hibernate-processor'
 *     }
 * }
 * </pre>
 * </p>
 *
 * @since 1.13.0
 */
class ModelgenExtension {

    /**
     * Suppresses Jakarta Data static metamodel generation ({@code _Entity}) even when
     * {@code jakarta.data:jakarta.data-api} is present on the compilation classpath.
     * <p>
     * When set to {@code true}, passes {@code -AsuppressJakartaDataMetamodel=true} to the
     * Java compiler. Defaults to {@code false}.
     * </p>
     *
     * @return A lazy property controlling Jakarta Data metamodel suppression.
     */
    final Property<Boolean> suppressJakartaData

    /**
     * Controls whether {@code @Generated} annotations are emitted on generated static metamodel classes.
     * <p>
     * When configured, passes {@code -AaddGeneratedAnnotation=<true|false>} to the Java compiler.
     * Setting this to {@code false} is useful in modular Java (JPMS) projects to avoid declaring
     * {@code requires static java.compiler;} in {@code module-info.java}.
     * </p>
     *
     * @return A lazy property controlling {@code @Generated} annotation emission.
     */
    final Property<Boolean> addGeneratedAnnotation

    /**
     * Controls whether ISO-8601 generation timestamps are included in {@code @Generated(date = ...)}
     * annotations on generated static metamodel classes.
     * <p>
     * When configured, passes {@code -AaddGenerationDate=<true|false>} to the Java compiler.
     * Disabling timestamps helps ensure reproducible build outputs across machines.
     * </p>
     *
     * @return A lazy property controlling generation timestamp emission.
     */
    final Property<Boolean> addGenerationDate

    /**
     * Optional override for the default annotation processor Maven coordinate provisioned into
     * the {@code modelgenProcessor} configuration when no custom processor dependency is declared.
     * <p>
     * When unset, {@link persist.hibernate.gradle.plugin.HibernateJpamodelgenPlugin} automatically
     * selects {@code org.hibernate.orm:hibernate-jpamodelgen} for Hibernate 6.x or
     * {@code org.hibernate.orm:hibernate-processor} for Hibernate 7.0+.
     * </p>
     *
     * @return A lazy property holding the overriding Maven coordinate notation
     *         (e.g., {@code "org.hibernate.orm:hibernate-processor"}).
     */
    final Property<String> processorArtifact

    /**
     * Constructs a new {@code ModelgenExtension} instance using Gradle's injected {@link ObjectFactory}.
     *
     * @param objects The injected object factory used to create lazy Gradle properties.
     */
    @Inject
    ModelgenExtension(ObjectFactory objects) {
        this.suppressJakartaData = objects.property(Boolean).convention(false)
        this.addGeneratedAnnotation = objects.property(Boolean)
        this.addGenerationDate = objects.property(Boolean)
        this.processorArtifact = objects.property(String)
    }

}
