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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import persistence.tools.SchemaExporter;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HibernateSchemaExporterTest {

    private static final List<String> MODEL_ENTITY_CLASS_NAMES = List.of(
        "hibernate.javax.persistence.tools.model.Product",
        "hibernate.javax.persistence.tools.model.Supplier",
        "hibernate.javax.persistence.tools.model.Warehouse",
        "hibernate.javax.persistence.tools.model.StockMovement"
    );

    private static final List<String> ORDER_ENTITY_CLASS_NAMES = List.of(
        "hibernate.javax.persistence.tools.model.Customer",
        "hibernate.javax.persistence.tools.model.Order",
        "hibernate.javax.persistence.tools.model.OrderItem"
    );

    @Test
    void of_withNullEntityClassNames_throwsNullPointerException() {
        assertThatThrownBy(() -> HibernateSchemaExporter.of(null, null, Collections.emptyMap(), getClass().getClassLoader()))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void of_withNullClassLoader_throwsNullPointerException() {
        assertThatThrownBy(() -> HibernateSchemaExporter.of(List.of("SomeClass"), null, Collections.emptyMap(), null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void export_withNullAction_throwsNullPointerException(@TempDir Path tempDir) {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        File file = tempDir.resolve("ddl.sql").toFile();
        assertThatThrownBy(() -> exporter.export(null, file))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> exporter.export(null, new ByteArrayOutputStream()))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> exporter.export(null, new StringWriter()))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void export_withNullTargets_throwsNullPointerException() {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        assertThatThrownBy(() -> exporter.export(SchemaExporter.Action.CREATE, (File) null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> exporter.export(SchemaExporter.Action.CREATE, (OutputStream) null))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> exporter.export(SchemaExporter.Action.CREATE, (Writer) null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    void export_createActionToWriter_generatesTableCreationStatements() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        StringWriter writer = new StringWriter();
        exporter.export(SchemaExporter.Action.CREATE, writer);
        String ddl = writer.toString();

        assertThat(ddl)
            .containsIgnoringCase("create table Product")
            .containsIgnoringCase("create table Supplier")
            .containsIgnoringCase("create table Warehouse")
            .containsIgnoringCase("create table stock_movement");
    }

    @Test
    void export_dropActionToWriter_generatesTableDropStatements() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        StringWriter writer = new StringWriter();
        exporter.export(SchemaExporter.Action.DROP, writer);
        String ddl = writer.toString();

        assertThat(ddl)
            .containsIgnoringCase("drop table")
            .containsIgnoringCase("Product")
            .containsIgnoringCase("Supplier")
            .containsIgnoringCase("Warehouse")
            .containsIgnoringCase("stock_movement");
    }

    @Test
    void export_bothActionToWriter_generatesDropAndCreateStatements() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        StringWriter writer = new StringWriter();
        exporter.export(SchemaExporter.Action.BOTH, writer);
        String ddl = writer.toString();

        assertThat(ddl)
            .containsIgnoringCase("drop table")
            .containsIgnoringCase("create table");
    }

    @Test
    void export_createActionToOutputStream_generatesTableCreationStatements() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        exporter.export(SchemaExporter.Action.CREATE, outputStream);
        String ddl = outputStream.toString(StandardCharsets.UTF_8);

        assertThat(ddl)
            .containsIgnoringCase("create table Product")
            .containsIgnoringCase("create table Supplier")
            .containsIgnoringCase("create table Warehouse")
            .containsIgnoringCase("create table stock_movement");
    }

    @Test
    void export_dropActionToOutputStream_generatesTableDropStatements() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        exporter.export(SchemaExporter.Action.DROP, outputStream);
        String ddl = outputStream.toString(StandardCharsets.UTF_8);

        assertThat(ddl)
            .containsIgnoringCase("drop table");
    }

    @Test
    void export_bothActionToOutputStream_generatesDropAndCreateStatements() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        exporter.export(SchemaExporter.Action.BOTH, outputStream);
        String ddl = outputStream.toString(StandardCharsets.UTF_8);

        assertThat(ddl)
            .containsIgnoringCase("drop table")
            .containsIgnoringCase("create table");
    }

    @Test
    void export_createActionToFile_generatesTableCreationStatements(@TempDir Path tempDir) throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        File ddlFile = tempDir.resolve("create-schema.sql").toFile();
        exporter.export(SchemaExporter.Action.CREATE, ddlFile);

        assertThat(ddlFile).exists().isNotEmpty();
        String ddl = Files.readString(ddlFile.toPath());

        assertThat(ddl)
            .containsIgnoringCase("create table Product")
            .containsIgnoringCase("create table Supplier")
            .containsIgnoringCase("create table Warehouse")
            .containsIgnoringCase("create table stock_movement");
    }

    @Test
    void export_dropActionToFile_generatesTableDropStatements(@TempDir Path tempDir) throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        File ddlFile = tempDir.resolve("drop-schema.sql").toFile();
        exporter.export(SchemaExporter.Action.DROP, ddlFile);

        assertThat(ddlFile).exists().isNotEmpty();
        String ddl = Files.readString(ddlFile.toPath());

        assertThat(ddl)
            .containsIgnoringCase("drop table");
    }

    @Test
    void export_bothActionToFile_generatesDropAndCreateStatements(@TempDir Path tempDir) throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            Collections.emptyList(),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        File ddlFile = tempDir.resolve("both-schema.sql").toFile();
        exporter.export(SchemaExporter.Action.BOTH, ddlFile);

        assertThat(ddlFile).exists().isNotEmpty();
        String ddl = Files.readString(ddlFile.toPath());

        assertThat(ddl)
            .containsIgnoringCase("drop table")
            .containsIgnoringCase("create table");
    }

    @Test
    void export_withCustomSettings_appliesSettingsSuccessfully() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            MODEL_ENTITY_CLASS_NAMES,
            null,
            Map.of("hibernate.format_sql", "false"),
            getClass().getClassLoader()
        );

        StringWriter writer = new StringWriter();
        exporter.export(SchemaExporter.Action.CREATE, writer);
        String ddl = writer.toString();

        assertThat(ddl).isNotEmpty();
    }

    @Test
    void export_createWithReferencedEntities_emitsOwnedTablesAndForeignKeysOnly() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            ORDER_ENTITY_CLASS_NAMES,
            List.of("hibernate.javax.persistence.tools.model.Product"),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        StringWriter writer = new StringWriter();
        exporter.export(SchemaExporter.Action.CREATE, writer);
        String ddl = writer.toString();

        // Owned tables and foreign keys (including FK to external Product) must be present
        assertThat(ddl)
            .containsIgnoringCase("create table Customer")
            .containsIgnoringCase("create table customer_order")
            .containsIgnoringCase("create table order_item")
            .containsIgnoringCase("foreign key")
            .containsIgnoringCase("references Customer")
            .containsIgnoringCase("references customer_order")
            .containsIgnoringCase("references Product");

        // External referenced table must NOT be created
        assertThat(ddl)
            .doesNotContainIgnoringCase("create table Product");
    }

    @Test
    void export_dropWithReferencedEntities_dropsOwnedTablesOnly() throws IOException {
        HibernateSchemaExporter exporter = HibernateSchemaExporter.of(
            ORDER_ENTITY_CLASS_NAMES,
            List.of("hibernate.javax.persistence.tools.model.Product"),
            Collections.emptyMap(),
            getClass().getClassLoader()
        );

        StringWriter writer = new StringWriter();
        exporter.export(SchemaExporter.Action.DROP, writer);
        String ddl = writer.toString();

        assertThat(ddl)
            .containsIgnoringCase("Customer")
            .containsIgnoringCase("customer_order")
            .containsIgnoringCase("order_item")
            .doesNotContainIgnoringCase("Product");
    }

}
