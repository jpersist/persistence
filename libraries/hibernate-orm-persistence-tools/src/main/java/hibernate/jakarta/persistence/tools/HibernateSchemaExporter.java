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

package hibernate.jakarta.persistence.tools;

import hibernate.base.persistence.tools.HibernateUtil;
import hibernate.jakarta.persistence.tools.internal.NoOpConnectionProvider;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.relational.Namespace;
import org.hibernate.boot.model.relational.Sequence;
import org.hibernate.boot.registry.BootstrapServiceRegistryBuilder;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.mapping.*;
import org.hibernate.mapping.Collection;
import org.hibernate.tool.schema.SourceType;
import org.hibernate.tool.schema.TargetType;
import org.hibernate.tool.schema.internal.ExceptionHandlerHaltImpl;
import org.hibernate.tool.schema.internal.exec.ScriptTargetOutputToWriter;
import org.hibernate.tool.schema.spi.*;
import persistence.tools.SchemaExporter;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.util.*;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Hibernate ORM&nbsp;6 implementation of {@link SchemaExporter} that generates offline DDL
 * scripts ({@code CREATE}, {@code DROP}, or {@code BOTH}) from Jakarta Persistence
 * entity metadata without requiring an active database connection.
 *
 * <p>Uses Hibernate ORM&nbsp;6 {@link SchemaManagementTool} with a custom {@link ScriptTargetOutput}
 * targeting {@link File}, {@link OutputStream}, or {@link Writer} destinations. Predefined default
 * settings provide offline dialect and formatting options, while connection invariants guarantee
 * that live database interactions and background metadata inspection remain disabled.</p>
 *
 * <h2>Modular Cross-Project DDL Export</h2>
 * <p>Supports modular cross-project schema export when external entity classes are provided via
 * {@code referencedEntityClassNames}. All entity classes (both owned and referenced) are registered
 * in the {@link org.hibernate.boot.Metadata} to correctly resolve cross-module entity relationships and foreign keys.
 * When referenced entities are present, a schema filter (via {@link org.hibernate.tool.schema.spi.SchemaFilterProvider})
 * is automatically registered to restrict table creation and drop statements exclusively to the tables,
 * join tables, and collection tables owned by {@code entityClassNames}, filtering out tables belonging
 * to external referenced entities.</p>
 *
 * @since 2.2.0
 * @see SchemaExporter
 * @see hibernate.jakarta.persistence.tools.provider.HibernateSchemaExporterFactory
 */
public class HibernateSchemaExporter implements SchemaExporter {

    private static final Map<String, Object> DEFAULT_SETTINGS = Map.of(
        AvailableSettings.JAKARTA_HBM2DDL_DATABASE_ACTION, "none",
        AvailableSettings.JAKARTA_HBM2DDL_DB_VERSION, "2.2.224",
        AvailableSettings.DIALECT, "org.hibernate.dialect.H2Dialect",
        AvailableSettings.HBM2DDL_DELIMITER, ";",
        AvailableSettings.FORMAT_SQL, "true"
    );

    private static final Map<String, Object> INVARIANT_SETTINGS = Map.of(
        AvailableSettings.CONNECTION_PROVIDER, NoOpConnectionProvider.class.getName(),
        AvailableSettings.ALLOW_METADATA_ON_BOOT, "false"
    );

    private final List<String> entityClassNames;
    private final List<String> referencedEntityClassNames;
    private final Map<String, Object> settings;
    private final ClassLoader classLoader;

    private HibernateSchemaExporter(List<String> entityClassNames,
                                    List<String> referencedEntityClassNames,
                                    Map<String, Object> settings,
                                    ClassLoader classLoader) {
        this.entityClassNames = List.copyOf(Objects.requireNonNull(entityClassNames, "entityClassNames must not be null"));
        this.referencedEntityClassNames = Optional.ofNullable(referencedEntityClassNames)
            .map(List::copyOf)
            .orElse(List.of());
        this.classLoader = Objects.requireNonNull(classLoader, "classLoader must not be null");
        this.settings = HibernateUtil.mergeSettings(DEFAULT_SETTINGS, settings, INVARIANT_SETTINGS);
    }

    /**
     * Creates a new {@code HibernateSchemaExporter} for the specified owned and referenced
     * entity class names, configuration settings, and class loader.
     *
     * <p>When {@code referencedEntityClassNames} is provided and non-empty, the exporter will register
     * all entities to resolve relationships but will restrict DDL output to tables belonging to the
     * owned {@code entityClassNames}.</p>
     *
     * @param entityClassNames           the list of fully-qualified entity class names to include; must not be {@code null}
     * @param referencedEntityClassNames the list of fully-qualified external entity class names referenced by owned entities; may be {@code null}
     * @param settings                   custom configuration overrides (e.g.&nbsp;target SQL dialect or delimiter); may be {@code null}
     * @param classLoader                the class loader used to load entity classes and resources; must not be {@code null}
     * @return a new {@code HibernateSchemaExporter} instance
     * @throws NullPointerException if {@code entityClassNames} or {@code classLoader} is {@code null}
     * @since 2.3.0
     */
    public static HibernateSchemaExporter of(List<String> entityClassNames, List<String> referencedEntityClassNames, Map<String, Object> settings, ClassLoader classLoader) {
        return new HibernateSchemaExporter(entityClassNames, referencedEntityClassNames, settings, classLoader);
    }

    /**
     * {@inheritDoc}
     *
     * @param action the schema generation action ({@code CREATE}, {@code DROP}, or {@code BOTH}); must not be {@code null}
     * @param file   the destination file to write the generated DDL statements to; must not be {@code null}
     * @throws IOException          if an I/O error occurs while creating or writing to the file
     * @throws NullPointerException if {@code action} or {@code file} is {@code null}
     */
    @Override
    public void export(Action action, File file) throws IOException {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(file, "file must not be null");
        try (Writer writer = HibernateUtil.toWriter(file)) {
            export(action, writer);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @param action the schema generation action ({@code CREATE}, {@code DROP}, or {@code BOTH}); must not be {@code null}
     * @param stream the output stream to write the generated DDL statements to; must not be {@code null}
     * @throws IOException          if an I/O error occurs while writing to the stream
     * @throws NullPointerException if {@code action} or {@code stream} is {@code null}
     */
    @Override
    public void export(Action action, OutputStream stream) throws IOException {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(stream, "stream must not be null");
        try (Writer writer = HibernateUtil.toWriter(stream)) {
            export(action, writer);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @param action the schema generation action ({@code CREATE}, {@code DROP}, or {@code BOTH}); must not be {@code null}
     * @param writer the writer to receive the generated DDL statements; must not be {@code null}
     * @throws IOException          if an I/O error occurs while writing
     * @throws NullPointerException if {@code action} or {@code writer} is {@code null}
     */
    @Override
    public void export(Action action, Writer writer) throws IOException {
        Objects.requireNonNull(action, "action must not be null");
        Objects.requireNonNull(writer, "writer must not be null");
        ScriptTargetOutput output = new ScriptTargetOutputToWriter(writer);
        exportToTargetOutput(action, output);
        writer.flush();
    }

    private void exportToTargetOutput(Action action, ScriptTargetOutput scriptTargetOutput) {
        var bootstrapRegistry = new BootstrapServiceRegistryBuilder()
            .applyClassLoader(classLoader)
            .build();

        var serviceRegistry = new StandardServiceRegistryBuilder(bootstrapRegistry)
            .applySettings(settings)
            .build();

        StandardServiceRegistry exportRegistry = null;
        try {
            var sources = new MetadataSources(serviceRegistry);
            var combinedEntityClassNames = HibernateUtil.combineEntityClassNames(entityClassNames, referencedEntityClassNames);
            combinedEntityClassNames.forEach(sources::addAnnotatedClassName);

            var metadata = sources.buildMetadata();

            var activeRegistry = serviceRegistry;
            var activeSettings = settings;

            if (!referencedEntityClassNames.isEmpty()) {
                Set<String> ownedTables = resolveOwnedTableNames(metadata, entityClassNames);
                Map<String, Object> filteredSettings = new HashMap<>(settings);
                filteredSettings.put(
                    AvailableSettings.HBM2DDL_FILTER_PROVIDER,
                    createOwnedTablesFilterProvider(ownedTables)
                );

                exportRegistry = new StandardServiceRegistryBuilder(bootstrapRegistry)
                    .applySettings(filteredSettings)
                    .build();
                activeRegistry = exportRegistry;
                activeSettings = filteredSettings;
            }

            var tool = activeRegistry.requireService(SchemaManagementTool.class);
            var options = SchemaManagementToolCoordinator.buildExecutionOptions(
                activeSettings,
                ExceptionHandlerHaltImpl.INSTANCE
            );

            var sourceDescriptor = new SourceDescriptor() {
                @Override
                public SourceType getSourceType() {
                    return SourceType.METADATA;
                }

                @Override
                public ScriptSourceInput getScriptSourceInput() {
                    return null;
                }
            };

            var targetDescriptor = new TargetDescriptor() {
                @Override
                public EnumSet<TargetType> getTargetTypes() {
                    return EnumSet.of(TargetType.SCRIPT);
                }

                @Override
                public ScriptTargetOutput getScriptTargetOutput() {
                    return scriptTargetOutput;
                }
            };

            switch (action) {
                case CREATE -> tool.getSchemaCreator(activeSettings)
                    .doCreation(metadata, options, ContributableMatcher.ALL, sourceDescriptor, targetDescriptor);
                case DROP -> tool.getSchemaDropper(activeSettings)
                    .doDrop(metadata, options, ContributableMatcher.ALL, sourceDescriptor, targetDescriptor);
                case BOTH -> {
                    tool.getSchemaDropper(activeSettings)
                        .doDrop(metadata, options, ContributableMatcher.ALL, sourceDescriptor, targetDescriptor);
                    tool.getSchemaCreator(activeSettings)
                        .doCreation(metadata, options, ContributableMatcher.ALL, sourceDescriptor, targetDescriptor);
                }
            }
        } finally {
            if (exportRegistry != null) {
                StandardServiceRegistryBuilder.destroy(exportRegistry);
            }
            StandardServiceRegistryBuilder.destroy(serviceRegistry);
        }
    }

    private static Set<String> resolveOwnedTableNames(Metadata metadata, List<String> ownedEntityClassNames) {
        Set<String> ownedClasses = new HashSet<>(ownedEntityClassNames);
        Set<String> ownedTables = new HashSet<>();

        for (PersistentClass pc : metadata.getEntityBindings()) {
            if (ownedClasses.contains(pc.getClassName())) {
                ownedTables.add(pc.getTable().getName());
                pc.getJoins().forEach(join -> ownedTables.add(join.getTable().getName()));
                pc.getProperties().forEach(prop -> {
                    if (prop.getValue() instanceof Collection collection && collection.getCollectionTable() != null) {
                        ownedTables.add(collection.getCollectionTable().getName());
                    }
                });
            }
        }
        return ownedTables;
    }

    private static SchemaFilterProvider createOwnedTablesFilterProvider(Set<String> ownedTables) {
        SchemaFilter filter = new SchemaFilter() {
            @Override
            public boolean includeNamespace(Namespace namespace) {
                return true;
            }

            @Override
            public boolean includeTable(Table table) {
                return ownedTables.contains(table.getName());
            }

            @Override
            public boolean includeSequence(Sequence sequence) {
                return true;
            }
        };

        return new SchemaFilterProvider() {
            @Override
            public SchemaFilter getCreateFilter() {
                return filter;
            }

            @Override
            public SchemaFilter getDropFilter() {
                return filter;
            }

            @Override
            public SchemaFilter getTruncatorFilter() {
                return filter;
            }

            @Override
            public SchemaFilter getMigrateFilter() {
                return filter;
            }

            @Override
            public SchemaFilter getValidateFilter() {
                return filter;
            }
        };
    }

}
