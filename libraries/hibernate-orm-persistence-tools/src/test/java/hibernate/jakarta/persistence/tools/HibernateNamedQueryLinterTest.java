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

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.NamedQueries;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.NamedStoredProcedureQueries;
import jakarta.persistence.NamedStoredProcedureQuery;
import jakarta.persistence.ParameterMode;
import jakarta.persistence.StoredProcedureParameter;
import jakarta.persistence.Table;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import persistence.tools.LintDiagnostic;
import persistence.tools.LintSeverity;
import persistence.tools.LintSubjectType;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HibernateNamedQueryLinterTest {

    @Test
    void of_withNullEntityClassNames_throwsNullPointerException() {
        assertThatThrownBy(() -> HibernateNamedQueryLinter.of(null, Collections.emptyMap(), getClass().getClassLoader()))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void of_withNullClassLoader_throwsNullPointerException() {
        assertThatThrownBy(() -> HibernateNamedQueryLinter.of(List.of("SomeClass"), Collections.emptyMap(), null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void lint_withEmptyEntityList_returnsEmptyDiagnostics() {
        HibernateNamedQueryLinter linter = HibernateNamedQueryLinter.of(
            List.of(),
            null,
            getClass().getClassLoader()
        );

        assertThat(linter.lint()).isEmpty();
    }

    @Test
    void lint_withPlainEntityWithoutDeclarations_skipsBootstrapAndReturnsEmptyDiagnostics() {
        HibernateNamedQueryLinter linter = HibernateNamedQueryLinter.of(
            List.of(PlainEntity.class.getName()),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        assertThat(linter.lint()).isEmpty();
    }

    @Test
    void lint_withValidQueriesAndStoredProcedures_returnsNoDiagnostics() {
        HibernateNamedQueryLinter linter = HibernateNamedQueryLinter.of(
            List.of(ValidQueryEntity.class.getName()),
            Map.of("hibernate.format_sql", "true"),
            getClass().getClassLoader()
        );

        assertThat(linter.lint()).isEmpty();
    }

    @Test
    void lint_withInvalidQueryAndNonCamelCaseParameters_reportsDiagnosticsWithDeclaringClass() {
        HibernateNamedQueryLinter linter = HibernateNamedQueryLinter.of(
            List.of(ValidQueryEntity.class.getName(), InvalidQueryEntity.class.getName()),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        List<LintDiagnostic> diagnostics = linter.lint();

        // 1. Broken JPQL path -> JPQL001 (ERROR)
        assertThat(diagnostics)
            .filteredOn(d -> "JPQL001".equals(d.ruleId()))
            .singleElement()
            .satisfies(d -> {
                assertThat(d.severity()).isEqualTo(LintSeverity.ERROR);
                assertThat(d.className()).isEqualTo(InvalidQueryEntity.class.getName());
                assertThat(d.subjectType()).isEqualTo(LintSubjectType.NAMED_QUERY);
                assertThat(d.subjectName()).isEqualTo("InvalidQueryEntity.brokenPath");
                assertThat(d.message()).isNotBlank();
            });

        // 2. Non-camelCase query & procedure parameters -> JPQL003 (WARNING)
        assertThat(diagnostics)
            .filteredOn(d -> "JPQL003".equals(d.ruleId()))
            .hasSize(2)
            .allSatisfy(d -> {
                assertThat(d.severity()).isEqualTo(LintSeverity.WARNING);
                assertThat(d.className()).isEqualTo(InvalidQueryEntity.class.getName());
            })
            .extracting(LintDiagnostic::subjectType, LintDiagnostic::subjectName, LintDiagnostic::message)
            .containsExactlyInAnyOrder(
                Tuple.tuple(
                    LintSubjectType.PARAMETER,
                    "InvalidQueryEntity.snakeCaseParam",
                    "Parameter ':user_code' breaks strict camelCase style conventions."
                ),
                Tuple.tuple(
                    LintSubjectType.PARAMETER,
                    "InvalidQueryEntity.badProcParam",
                    "Parameter ':proc_param' breaks strict camelCase style conventions."
                )
            );
    }

    @Test
    void lint_withSeverityOverrides_remapsAndSuppressesRules() {
        HibernateNamedQueryLinter linter = HibernateNamedQueryLinter.of(
            List.of(InvalidQueryEntity.class.getName()),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        Map<String, LintSeverity> overrides = Map.of(
            "JPQL001", LintSeverity.OFF,
            "JPQL003", LintSeverity.ERROR
        );

        List<LintDiagnostic> diagnostics = linter.lint(overrides);

        assertThat(diagnostics)
            .hasSize(2)
            .allSatisfy(d -> {
                assertThat(d.ruleId()).isEqualTo("JPQL003");
                assertThat(d.severity()).isEqualTo(LintSeverity.ERROR);
            });
    }

    @Test
    void lint_withMissingEntityClass_throwsIllegalArgumentException() {
        HibernateNamedQueryLinter linter = HibernateNamedQueryLinter.of(
            List.of("hibernate.jakarta.persistence.tools.NonExistentEntity"),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        assertThatThrownBy(linter::lint)
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("NonExistentEntity");
    }

    // --- Test Entities ---

    @Entity(name = "PlainEntity")
    @Table(name = "plain_entity")
    public static class PlainEntity {

        @Id
        private Long id;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }
    }

    @Entity(name = "ValidQueryEntity")
    @Table(name = "valid_query_entity")
    @NamedQueries({
        @NamedQuery(
            name = "ValidQueryEntity.findAll",
            query = "SELECT v FROM ValidQueryEntity v"
        ),
        @NamedQuery(
            name = "ValidQueryEntity.findByCode",
            query = "SELECT v FROM ValidQueryEntity v WHERE v.code = :entityCode"
        )
    })
    @NamedStoredProcedureQueries({
        @NamedStoredProcedureQuery(
            name = "ValidQueryEntity.archiveProc",
            procedureName = "sp_archive_valid",
            parameters = {
                @StoredProcedureParameter(name = "cutoffDate", type = String.class, mode = ParameterMode.IN)
            }
        )
    })
    public static class ValidQueryEntity {

        @Id
        private Long id;

        private String code;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }
    }

    @Entity(name = "InvalidQueryEntity")
    @Table(name = "invalid_query_entity")
    @NamedQueries({
        @NamedQuery(
            name = "InvalidQueryEntity.brokenPath",
            query = "SELECT i FROM InvalidQueryEntity i WHERE i.nonExistentField = :validParam"
        ),
        @NamedQuery(
            name = "InvalidQueryEntity.snakeCaseParam",
            query = "SELECT i FROM InvalidQueryEntity i WHERE i.code = :user_code"
        )
    })
    @NamedStoredProcedureQuery(
        name = "InvalidQueryEntity.badProcParam",
        procedureName = "sp_bad_param",
        parameters = {
            @StoredProcedureParameter(name = "proc_param", type = String.class, mode = ParameterMode.IN)
        }
    )
    public static class InvalidQueryEntity {

        @Id
        private Long id;

        private String code;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }
    }

}
