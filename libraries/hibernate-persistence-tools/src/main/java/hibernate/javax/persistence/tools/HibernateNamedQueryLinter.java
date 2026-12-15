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

package hibernate.javax.persistence.tools;

import hibernate.base.persistence.tools.AbstractNamedQueryLinter;
import javax.persistence.*;

import hibernate.base.persistence.tools.HibernateUtil;
import hibernate.base.persistence.tools.QueryLintRule;
import hibernate.javax.persistence.tools.internal.NoOpConnectionProvider;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.BootstrapServiceRegistryBuilder;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.cfg.annotations.NamedProcedureCallDefinition;
import org.hibernate.engine.spi.NamedQueryDefinition;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.hql.spi.QueryTranslator;
import org.hibernate.hql.spi.QueryTranslatorFactory;
import persistence.tools.LintDiagnostic;
import persistence.tools.LintSubjectType;

import java.util.*;

/**
 * Hibernate&nbsp;5 / Legacy Java Persistence ({@code javax.persistence}) implementation of
 * {@link persistence.tools.NamedQueryLinter}.
 *
 * <p>Scans configured entity classes via {@link #scanDeclarations()} without initializing them,
 * skipping Hibernate bootstrap entirely when no named-query or stored-procedure annotations are
 * present. When declarations exist, it bootstraps an offline Hibernate&nbsp;5
 * {@code SessionFactory} with bytecode enhancement, caching, and JDBC metadata access disabled,
 * compiles discovered {@code @NamedQuery} and {@code @NamedQueries} declarations with Hibernate's
 * AST query translator, and resolves {@code @NamedStoredProcedureQuery} and
 * {@code @NamedStoredProcedureQueries} declarations with Hibernate's procedure-call memento.</p>
 *
 * <p>Query translation failures are reported with rule {@code JPQL001}, and failures resolving
 * stored-procedure metadata are reported with rule {@code JPQL002}; both default to
 * {@link persistence.tools.LintSeverity#ERROR}. Non-camelCase parameter names produce
 * {@code JPQL003} warnings, defaulting to {@link persistence.tools.LintSeverity#WARNING}; for
 * stored procedures, this check applies when Hibernate uses named parameter metadata. Callers may
 * override any rule's severity or suppress it using {@link persistence.tools.LintSeverity#OFF}.
 * The linter does not verify database-side procedure existence or behavior.</p>
 *
 * <p>Query and stored-procedure findings use {@link LintSubjectType#NAMED_QUERY} or
 * {@link LintSubjectType#STORED_PROCEDURE}, respectively, with the declaration's logical name as
 * {@code subjectName}. Parameter-style findings use {@link LintSubjectType#PARAMETER}; their
 * {@code subjectName} is the enclosing declaration name, and the specific parameter appears in the
 * diagnostic message. When a declaration cannot be attributed to one configured entity, its
 * {@code className} uses the linter's fallback context.</p>
 *
 * @since 1.4.0
 */
public class HibernateNamedQueryLinter extends AbstractNamedQueryLinter {

    private static final Map<String, Object> DEFAULT_SETTINGS = Map.of(
        AvailableSettings.HBM2DDL_DATABASE_ACTION, "none",
        AvailableSettings.DIALECT, "org.hibernate.dialect.H2Dialect",
        AvailableSettings.JPA_QUERY_COMPLIANCE, "true"
    );

    private static final Map<String, Object> INVARIANT_SETTINGS = Map.of(
        AvailableSettings.CONNECTION_PROVIDER, NoOpConnectionProvider.class.getName(),
        "hibernate.temp.use_jdbc_metadata_defaults", "false",
        AvailableSettings.QUERY_STARTUP_CHECKING, "false",
        AvailableSettings.BYTECODE_PROVIDER, "none",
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
     * Creates a linter that uses Hibernate&nbsp;5 to bootstrap and validate named-object metadata.
     * Entity classes are loaded without initialization using {@code classLoader}; the supplied
     * Hibernate settings are copied, with {@code null} treated as an empty map.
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
        Map<String, List<String>> declaredProcedureParams = declarations.procedureParametersByName();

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

                QueryTranslatorFactory translatorFactory =
                    sessionFactory.getServiceRegistry().requireService(QueryTranslatorFactory.class);

                // 1. Validate all @NamedQuery definitions discovered by Hibernate 5
                for (NamedQueryDefinition def : metadata.getNamedQueryDefinitions()) {
                    String queryName = def.getName();
                    String targetClass = declaringClassByQueryName.getOrDefault(queryName, resolveFallbackEntityName());
                    try {
                        QueryTranslator translator = translatorFactory.createQueryTranslator(
                            queryName,
                            def.getQueryString(),
                            Collections.emptyMap(),
                            sessionFactory,
                            null
                        );
                        translator.compile(Collections.emptyMap(), false);

                        Set<String> namedParams = translator.getParameterTranslations().getNamedParameterInformationMap().keySet();
                        checkParameterNaming(targetClass, queryName, namedParams, diagnostics);
                    } catch (Exception e) {
                        String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                        diagnostics.add(QueryLintRule.INVALID_NAMED_QUERY.diagnostic(
                            targetClass, LintSubjectType.NAMED_QUERY, queryName, msg
                        ));
                    }
                }

                // 2. Validate all @NamedStoredProcedureQuery definitions discovered by Hibernate 5
                for (NamedProcedureCallDefinition def : metadata.getNamedProcedureCallDefinitions()) {
                    String procName = def.getRegisteredName();
                    String targetClass = declaringClassByQueryName.getOrDefault(procName, resolveFallbackEntityName());
                    List<String> procParams = declaredProcedureParams.getOrDefault(procName, List.of());
                    checkParameterNaming(targetClass, procName, procParams, diagnostics);
                }
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(serviceRegistry);
        }
    }

}
