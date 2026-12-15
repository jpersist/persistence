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

import hibernate.base.persistence.tools.AbstractNamedQueryLinter;
import hibernate.base.persistence.tools.HibernateUtil;
import hibernate.base.persistence.tools.QueryLintRule;
import hibernate.jakarta.persistence.tools.internal.NoOpConnectionProvider;
import jakarta.persistence.*;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.BootstrapServiceRegistryBuilder;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.query.hql.HqlTranslator;
import org.hibernate.query.sqm.tree.SqmStatement;
import org.hibernate.query.sqm.tree.expression.SqmParameter;
import persistence.tools.LintDiagnostic;
import persistence.tools.LintSubjectType;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Hibernate ORM&nbsp;6 / Jakarta Persistence implementation of {@link persistence.tools.NamedQueryLinter}.
 *
 * <p>Scans configured entity classes via {@link #scanDeclarations()} without initializing them,
 * skipping Hibernate bootstrap entirely when no named-query or stored-procedure annotations are
 * present. When declarations exist, it bootstraps an offline Hibernate ORM&nbsp;6
 * {@code SessionFactory} with bytecode enhancement, caching, and JDBC metadata access disabled,
 * translates discovered {@code @NamedQuery} and {@code @NamedQueries} declarations directly via
 * Hibernate's {@link org.hibernate.query.hql.HqlTranslator}, and validates
 * {@code @NamedStoredProcedureQuery} and {@code @NamedStoredProcedureQueries} definitions through
 * Hibernate's procedure-call metadata without opening a session.</p>
 *
 * <p>Query translation failures are reported with rule {@code JPQL001}, and failures resolving
 * stored-procedure metadata are reported with rule {@code JPQL002}; both default to
 * {@link persistence.tools.LintSeverity#ERROR}. Non-camelCase parameter names produce
 * {@code JPQL003} warnings, defaulting to {@link persistence.tools.LintSeverity#WARNING}. Callers
 * may override any rule by ID, and {@link persistence.tools.LintSeverity#OFF} suppresses its
 * diagnostics. The linter does not verify database-side procedure existence or behavior.</p>
 *
 * <p>Query and stored-procedure findings use {@link LintSubjectType#NAMED_QUERY} or
 * {@link LintSubjectType#STORED_PROCEDURE}, respectively, with the declaration's logical name as
 * {@code subjectName}. Parameter-style findings use {@link LintSubjectType#PARAMETER}; their
 * {@code subjectName} is the enclosing declaration name, and the specific parameter appears in the
 * diagnostic message. When a declaration cannot be attributed to one configured entity, its
 * {@code className} uses the linter's fallback context.</p>
 *
 * @since 2.4.0
 */
public class HibernateNamedQueryLinter extends AbstractNamedQueryLinter {

    private static final Map<String, Object> DEFAULT_SETTINGS = Map.of(
        AvailableSettings.JAKARTA_HBM2DDL_DATABASE_ACTION, "none",
        AvailableSettings.JAKARTA_HBM2DDL_DB_VERSION, "2.2.224",
        AvailableSettings.DIALECT, "org.hibernate.dialect.H2Dialect",
        AvailableSettings.JPA_QUERY_COMPLIANCE, "true"
    );

    private static final Map<String, Object> INVARIANT_SETTINGS = Map.of(
        AvailableSettings.CONNECTION_PROVIDER, NoOpConnectionProvider.class.getName(),
        AvailableSettings.ALLOW_METADATA_ON_BOOT, "false",
        AvailableSettings.QUERY_STARTUP_CHECKING, "false",
        AvailableSettings.USE_SECOND_LEVEL_CACHE, "false",
        AvailableSettings.USE_QUERY_CACHE, "false",
        AvailableSettings.GENERATE_STATISTICS, "false"
    );

    private HibernateNamedQueryLinter(List<String> entityClassNames,
                                     Map<String, String> settings,
                                     ClassLoader classLoader) {
        super(entityClassNames, settings, classLoader);
    }

    /**
     * Creates a linter that uses Hibernate ORM&nbsp;6 to bootstrap and validate named-object
     * metadata. Entity classes are loaded without initialization using {@code classLoader}; the
     * supplied Hibernate settings are copied, with {@code null} treated as an empty map.
     *
     * @param entityClassNames fully qualified entity class names to inspect; must not be {@code null}
     * @param settings Hibernate bootstrap settings; may be {@code null}
     * @param classLoader class loader used to load entity classes; must not be {@code null}
     * @return a configured named-query linter
     * @throws NullPointerException if {@code entityClassNames}, an entity name, a setting key or value,
     *                              or {@code classLoader} is {@code null}
     */
    public static HibernateNamedQueryLinter of(List<String> entityClassNames,
                                               Map<String, String> settings,
                                               ClassLoader classLoader) {
        return new HibernateNamedQueryLinter(entityClassNames, settings, classLoader);
    }

    /** {@inheritDoc} */
    @Override
    protected void lintQueries(List<LintDiagnostic> diagnostics) {
        DeclarationMetadata declarations = scanDeclarations();
        if (!declarations.hasDeclarations()) {
            return;
        }

        Map<String, String> declaringClassByQueryName = declarations.declaringClassByName();
        Map<String, List<String>> procParamsByName = declarations.procedureParametersByName();

        Map<String, Object> mergedSettings = HibernateUtil.mergeSettings(
            DEFAULT_SETTINGS, getSettings(), INVARIANT_SETTINGS
        );

        var bootstrapRegistry = new BootstrapServiceRegistryBuilder()
            .applyClassLoader(getClassLoader())
            .build();

        var serviceRegistry = new StandardServiceRegistryBuilder(bootstrapRegistry)
            .applySettings(mergedSettings)
            .build();

        try {
            var sources = new MetadataSources(serviceRegistry);
            getEntityClassNames().forEach(sources::addAnnotatedClassName);
            Metadata metadata = sources.buildMetadata();

            try (SessionFactoryImplementor sessionFactory =
                     (SessionFactoryImplementor) metadata.buildSessionFactory()) {

                HqlTranslator translator = sessionFactory.getQueryEngine().getHqlTranslator();

                // 1. Validate @NamedQuery definitions directly via HqlTranslator (JPQL001 & JPQL003)
                metadata.visitNamedHqlQueryDefinitions(def -> {
                    String queryName = def.getRegistrationName();
                    String targetClass = declaringClassByQueryName.getOrDefault(queryName, resolveFallbackEntityName());
                    try {
                        SqmStatement<?> sqm = translator.translate(def.getHqlString(), Object.class);
                        Set<String> namedParams = sqm.getSqmParameters().stream()
                            .map(SqmParameter::getName)
                            .filter(Objects::nonNull)
                            .collect(Collectors.toCollection(LinkedHashSet::new));
                        checkParameterNaming(targetClass, queryName, namedParams, diagnostics);
                    } catch (Exception e) {
                        String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                        diagnostics.add(QueryLintRule.INVALID_NAMED_QUERY.diagnostic(
                            targetClass, LintSubjectType.NAMED_QUERY, queryName, msg
                        ));
                    }
                });

                // 2. Validate @NamedStoredProcedureQuery definitions without opening a Session (JPQL002 & JPQL003)
                metadata.visitNamedProcedureCallDefinition(def -> {
                    String procName = def.getRegistrationName();
                    String targetClass = declaringClassByQueryName.getOrDefault(procName, resolveFallbackEntityName());
                    List<String> procParams = procParamsByName.getOrDefault(procName, List.of());
                    checkParameterNaming(targetClass, procName, procParams, diagnostics);
                });
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(serviceRegistry);
        }
    }

}
