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

package hibernate.base.persistence.tools;

import org.junit.jupiter.api.Test;
import persistence.tools.LintDiagnostic;
import persistence.tools.LintSeverity;
import persistence.tools.LintSubjectType;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AbstractNamedQueryLinterTest {

    @Test
    void shouldReturnEmptyListAndSkipExecutionWhenEntityListIsEmpty() {
        AtomicBoolean executed = new AtomicBoolean(false);
        TestNamedQueryLinter linter = new TestNamedQueryLinter(
            List.of(),
            Map.of(),
            getClass().getClassLoader(),
            (self, diagnostics) -> executed.set(true)
        );

        assertThat(linter.lint()).isEmpty();
        assertThat(executed).isFalse();
    }

    @Test
    void shouldReportNoDeclarationsWhenScanningPlainEntityClasses() {
        AtomicReference<AbstractNamedQueryLinter.DeclarationMetadata> metadataRef = new AtomicReference<>();
        TestNamedQueryLinter linter = new TestNamedQueryLinter(
            List.of(SampleEntity.class.getName(), OtherEntity.class.getName()),
            Collections.emptyMap(),
            getClass().getClassLoader(),
            (self, diagnostics) -> metadataRef.set(self.scanDeclarations())
        );

        assertThat(linter.lint()).isEmpty();
        assertThat(metadataRef.get()).satisfies(metadata -> {
            assertThat(metadata.hasDeclarations()).isFalse();
            assertThat(metadata.declaringClassByName()).isEmpty();
            assertThat(metadata.procedureParametersByName()).isEmpty();
        });
    }

    @Test
    void shouldPassValidCamelCaseParametersAndExposeProtectedAccessors() {
        AtomicReference<String> singleFallback = new AtomicReference<>();
        TestNamedQueryLinter linter = new TestNamedQueryLinter(
            List.of(SampleEntity.class.getName()),
            Map.of("hibernate.dialect", "org.hibernate.dialect.H2Dialect"),
            getClass().getClassLoader(),
            (self, diagnostics) -> {
                singleFallback.set(self.resolveFallbackEntityName());
                self.checkParameterNaming(SampleEntity.class.getName(), "Sample.findById", List.of("id", "orderStatus"), diagnostics);
                self.checkParameterNaming(SampleEntity.class.getName(), "Sample.noParams", null, diagnostics);
                self.checkParameterNaming(SampleEntity.class.getName(), "Sample.blankParam", Arrays.asList(null, " "), diagnostics);
            }
        );

        assertThat(linter.lint()).isEmpty();
        assertThat(singleFallback.get()).isEqualTo(SampleEntity.class.getName());
        assertThat(linter.getEntityClassNames()).containsExactly(SampleEntity.class.getName());
        assertThat(linter.getSettings()).containsEntry("hibernate.dialect", "org.hibernate.dialect.H2Dialect");
        assertThat(linter.getClassLoader()).isSameAs(getClass().getClassLoader());
    }

    @Test
    void shouldDetectNonCamelCaseParametersAndApplySeverityOverrides() {
        AtomicReference<String> multiFallback = new AtomicReference<>();
        TestNamedQueryLinter linter = new TestNamedQueryLinter(
            List.of(SampleEntity.class.getName(), OtherEntity.class.getName()),
            null,
            getClass().getClassLoader(),
            (self, diagnostics) -> {
                multiFallback.set(self.resolveFallbackEntityName());
                diagnostics.add(QueryLintRule.INVALID_NAMED_QUERY.diagnostic(
                    SampleEntity.class.getName(), LintSubjectType.NAMED_QUERY, "Sample.badQuery", "Invalid path"
                ));
                self.checkParameterNaming(
                    SampleEntity.class.getName(),
                    "Sample.findBySnakeCase",
                    List.of("validParam", "order_id", "UpperFirst"),
                    diagnostics
                );
            }
        );

        assertThat(linter.lint()).hasSize(3);
        assertThat(multiFallback.get()).isEqualTo("<persistence-unit>");

        List<LintDiagnostic> diagnostics = linter.lint();
        assertThat(diagnostics.get(0).ruleId()).isEqualTo("JPQL001");
        assertThat(diagnostics.get(1)).satisfies(d -> {
            assertThat(d.ruleId()).isEqualTo("JPQL003");
            assertThat(d.severity()).isEqualTo(LintSeverity.WARNING);
            assertThat(d.message()).contains(":order_id");
        });
        assertThat(diagnostics.get(2)).satisfies(d -> {
            assertThat(d.ruleId()).isEqualTo("JPQL003");
            assertThat(d.message()).contains(":UpperFirst");
        });

        // Promote JPQL003 to ERROR and suppress JPQL001 via OFF
        Map<String, LintSeverity> overrides = Map.of(
            "JPQL001", LintSeverity.OFF,
            "JPQL003", LintSeverity.ERROR
        );
        List<LintDiagnostic> overridden = linter.lint(overrides);
        assertThat(overridden)
            .hasSize(2)
            .allSatisfy(d -> {
                assertThat(d.ruleId()).isEqualTo("JPQL003");
                assertThat(d.severity()).isEqualTo(LintSeverity.ERROR);
            });
    }

    @Test
    void shouldIgnoreNonJpaAnnotationsWhenMappingDeclarationsToClasses() {
        AtomicReference<Map<String, String>> mapped = new AtomicReference<>();
        TestNamedQueryLinter linter = new TestNamedQueryLinter(
            List.of(SampleEntity.class.getName()),
            Collections.emptyMap(),
            getClass().getClassLoader(),
            (self, diagnostics) -> mapped.set(self.mapDeclarationsToClasses())
        );

        linter.lint();

        assertThat(mapped.get()).isEmpty();
    }

    @Test
    void shouldThrowIllegalArgumentExceptionWhenEntityClassNotFoundDuringMapping() {
        TestNamedQueryLinter linter = new TestNamedQueryLinter(
            List.of("com.example.NonExistentEntity"),
            Map.of(),
            getClass().getClassLoader(),
            (self, diagnostics) -> self.mapDeclarationsToClasses()
        );

        assertThatThrownBy(linter::lint)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("com.example.NonExistentEntity");
    }

    // --- Test Fixtures & Mock JPA Annotations ---

    public static class SampleEntity {
    }

    public static class OtherEntity {
    }

    @FunctionalInterface
    interface LintAction {
        void execute(AbstractNamedQueryLinter self, List<LintDiagnostic> diagnostics);
    }

    static class TestNamedQueryLinter extends AbstractNamedQueryLinter {

        private final LintAction action;

        TestNamedQueryLinter(List<String> entityClassNames,
                             Map<String, String> settings,
                             ClassLoader classLoader,
                             LintAction action) {
            super(entityClassNames, settings, classLoader);
            this.action = action;
        }

        @Override
        protected void lintQueries(List<LintDiagnostic> diagnostics) {
            action.execute(this, diagnostics);
        }
    }

}
