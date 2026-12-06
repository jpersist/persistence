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

package hibernate.jakarta.persistence.tools.provider;

import hibernate.jakarta.persistence.tools.HibernateSchemaExporter;
import persistence.tools.SchemaExporter;
import persistence.tools.spi.SchemaExporterFactory;

import java.util.List;
import java.util.Map;

/**
 * Hibernate ORM&nbsp;6 provider factory for {@link HibernateSchemaExporter}.
 *
 * <p>This factory is registered as a {@link java.util.ServiceLoader} provider and creates
 * {@link HibernateSchemaExporter} instances targeting the {@code "jakarta"} persistence namespace.
 * It supports modular cross-project DDL export by passing owned and referenced entity classes
 * to the underlying schema exporter.</p>
 *
 * @since 2.2.0
 * @see HibernateSchemaExporter
 * @see SchemaExporterFactory
 * @see HibernatePersistenceServiceProvider
 */
public class HibernateSchemaExporterFactory extends HibernatePersistenceServiceProvider implements SchemaExporterFactory {

    /**
     * Creates a new {@code HibernateSchemaExporterFactory}.
     */
    public HibernateSchemaExporterFactory() {
        // Default no args constructor
    }

    /**
     * {@inheritDoc}
     *
     * <p>Creates a {@link HibernateSchemaExporter} targeting Hibernate ORM&nbsp;6 with support for
     * modular cross-project entity references, delegating class loading to the current thread's
     * context class loader.</p>
     *
     * @param entityClassNames           fully qualified names of entity classes owned by the target module; must not be {@code null}
     * @param referencedEntityClassNames fully qualified names of referenced external entity classes; may be {@code null}
     * @param settings                   custom provider settings; may be {@code null}
     * @return a new {@link SchemaExporter} instance
     * @since 2.3.0
     */
    @Override
    public SchemaExporter newSchemaExporter(List<String> entityClassNames, List<String> referencedEntityClassNames, Map<String, Object> settings) {
        return HibernateSchemaExporter.of(entityClassNames, referencedEntityClassNames, settings, Thread.currentThread().getContextClassLoader());
    }

}
