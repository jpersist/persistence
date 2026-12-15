# 🛠️ Persistence Tools Libraries: Build-Time JPA Validation & Enhancement

![Maven Central](https://img.shields.io/maven-central/v/io.github.jpersist.tools/persistence-tools-api)
[![Quality gate status](https://sonarcloud.io/api/project_badges/measure?project=jpersist_persistence_libraries&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=jpersist_persistence_libraries)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=jpersist_persistence_libraries&metric=coverage)](https://sonarcloud.io/summary/new_code?id=jpersist_persistence_libraries)
![GitHub License](https://img.shields.io/github/license/jpersist/persistence)

The **Persistence Tools Libraries** (group `io.github.jpersist.tools`) provide a **vendor-agnostic API** and **reference implementations** for build-time validation, entity class linting, query parsing, database schema verification, offline DDL schema generation, and bytecode enhancement of JPA persistence artifacts — without deploying the application or running dynamic bytecode agents.

By decoupling tooling contracts from specific persistence providers, the core API enables consistent static analysis and schema generation across JPA specification baselines. The libraries ship with complete reference implementations powered by **Hibernate ORM 6** (for Jakarta Persistence / JPA 3.x) and **Hibernate 5** (for legacy Java Persistence / JPA 2.x), backed by a shared base infrastructure module.

---

## 📦 Modules

| Module | Artifact | Version | Description |
|:---|:---|:---|:---|
| **`persistence-tools-api`** | `io.github.jpersist.tools:persistence-tools-api` | `4.4.0` | Defines the vendor-agnostic public contracts and Service Provider Interfaces (SPIs): `PersistenceServiceProvider` (shared root), `PersistenceLinter` / `PersistenceLinterFactory` (generic linter base), `EntityModelLinter` / `EntityModelLinterFactory` (entity class linting), `NamedQueryLinter` / `NamedQueryLinterFactory` (named query & stored procedure diagnostic linting), `NamedObjectParser` / `NamedObjectParserFactory` (named query & stored procedure validation; `AutoCloseable`), `SchemaValidator` / `SchemaValidatorFactory` (database schema validation), `SchemaExporter` / `SchemaExporterFactory` (offline DDL schema export), and `Enhancer` / `EnhancerProvider` (bytecode enhancement). Contains no vendor-specific implementation; provider modules are discovered dynamically at runtime via the Java `ServiceLoader` mechanism. |
| **`hibernate-base-persistence-tools`** | `io.github.jpersist.tools:hibernate-base-persistence-tools` | `1.4.1` | Shared base module for Hibernate implementations. Provides base linting templates (`AbstractEntityModelLinter`, `AbstractNamedQueryLinter`), standard linting rule catalogs (`EntityLintRule`, `QueryLintRule`), common enhancement configuration options (`HibernateEnhancerOption`), and shared reflection, settings merging, severity override, DDL streaming, URL, and class-loading utilities (`HibernateUtil`). Transitively exposes `persistence-tools-api`. |
| **`hibernate-orm-persistence-tools`** | `io.github.jpersist.tools:hibernate-orm-persistence-tools` | `2.4.1` | Jakarta Persistence (JPA 3.x / `jakarta.*` namespace) reference implementation. Powered by **Hibernate ORM 6** to inspect entity models and named queries for anti-patterns, export offline DDL schema scripts, compile JPQL queries into Semantic Query Model (SQM) trees, validate persistence schemas against a live database, and enhance entity bytecode. |
| **`hibernate-persistence-tools`** | `io.github.jpersist.tools:hibernate-persistence-tools` | `1.4.1` | Legacy Java Persistence (JPA 2.x / `javax.*` namespace) reference implementation. Powered by **Hibernate 5** to inspect entity models and named queries for anti-patterns, export offline DDL schema scripts, validate JPQL queries using AST query translation, validate database schemas, and enhance entity bytecode. |
| **`persistence-tools-bom`** | `io.github.jpersist.tools:persistence-tools-bom` | `4.4.1` | Bill of Materials (BOM) for convenient, aligned dependency management across all Persistence Tools modules. |

---

## ⚡ Quick Start

### 1. Add the BOM and dependencies

#### Jakarta Persistence (JPA 3.x)

```groovy
dependencies {
    implementation platform('io.github.jpersist.tools:persistence-tools-bom:4.4.1')

    // Vendor-agnostic Persistence Tools API
    implementation 'io.github.jpersist.tools:persistence-tools-api'

    // Hibernate ORM 6 reference implementation provider
    runtimeOnly 'io.github.jpersist.tools:hibernate-orm-persistence-tools'
}
```

#### Legacy Persistence (JPA 2.x)

```groovy
dependencies {
    implementation platform('io.github.jpersist.tools:persistence-tools-bom:4.4.1')

    // Vendor-agnostic Persistence Tools API
    implementation 'io.github.jpersist.tools:persistence-tools-api'

    // Hibernate 5 reference implementation provider
    runtimeOnly 'io.github.jpersist.tools:hibernate-persistence-tools'
}
```

### 2. Enhance entity bytecode

Use `EnhancerProvider.getEnhancerProvider(String)` to discover the provider for a given JPA specification version (e.g. `"3.1"`), then obtain an `Enhancer` to transform compiled entity classes at build time:

```java
import hibernate.base.persistence.tools.HibernateEnhancerOption;
import persistence.tools.Enhancer;
import persistence.tools.spi.EnhancerProvider;

EnhancerProvider provider = EnhancerProvider.getEnhancerProvider("3.1");

Enhancer enhancer = provider.getEnhancer(
    classpathFiles,
    Map.of(
        HibernateEnhancerOption.LAZY_INITIALIZATION.value(), true,
        HibernateEnhancerOption.DIRTY_TRACKING.value(), true
    )
);

byte[] originalBytes = Files.readAllBytes(classFile);
byte[] enhancedBytes = enhancer.enhance("com.example.Order", originalBytes);
Files.write(classFile, enhancedBytes);
```

### 3. Lint entity classes

Use `EntityModelLinterFactory.newEntityModelLinterFactory(String)` to obtain the linter factory for a given JPA specification version (e.g. `"3.1"`), then create an `EntityModelLinter` to inspect entity classes at build time for structural defects and association mapping anti-patterns. Findings are represented by `LintDiagnostic` values with a typed `LintSubjectType` and provider-reported `subjectName`; Hibernate entity-level and attribute-level findings use `ENTITY` and `ATTRIBUTE` subjects, respectively:

```java
import persistence.tools.EntityModelLinter;
import persistence.tools.LintDiagnostic;
import persistence.tools.LintSeverity;
import persistence.tools.spi.EntityModelLinterFactory;

EntityModelLinterFactory factory = EntityModelLinterFactory.newEntityModelLinterFactory("3.1");

// Create linter with entity class names (optional: custom settings map)
EntityModelLinter linter = factory.newEntityModelLinter(entityClassNames);
List<LintDiagnostic> findings = linter.lint();

for (LintDiagnostic diagnostic : findings) {
    if (diagnostic.severity() == LintSeverity.ERROR) {
        System.err.printf("[%s] %s [%s: %s]: %s%n",
            diagnostic.ruleId(),
            diagnostic.className(),
            diagnostic.subjectType(),
            diagnostic.subjectName(),
            diagnostic.message());
    }
}

// Optional: override rule severities or suppress rules via LintSeverity.OFF
List<LintDiagnostic> overriddenFindings = linter.lint(Map.of(
    "JPA004", LintSeverity.ERROR,
    "JPA005", LintSeverity.OFF
));
```

### 4. Lint named queries & stored procedures

Use `NamedQueryLinterFactory.newNamedQueryLinterFactory(String)` to obtain the factory matching the JPA specification version, then create a `NamedQueryLinter` to inspect `@NamedQuery` and `@NamedStoredProcedureQuery` declarations across entity classes and report structured `LintDiagnostic` findings. The checks and rule IDs are provider-specific; the Hibernate 5 and Hibernate ORM 6 providers report `JPQL001`–`JPQL003`:

```java
import persistence.tools.LintDiagnostic;
import persistence.tools.LintSeverity;
import persistence.tools.NamedQueryLinter;
import persistence.tools.spi.NamedQueryLinterFactory;

NamedQueryLinterFactory factory = NamedQueryLinterFactory.newNamedQueryLinterFactory("3.1");

// Create linter with entity class names (optional: custom provider settings map)
NamedQueryLinter linter = factory.newNamedQueryLinter(entityClassNames);

// Optionally remap rule severities or suppress rules using LintSeverity.OFF
List<LintDiagnostic> findings = linter.lint(Map.of(
    "JPQL003", LintSeverity.ERROR
));

for (LintDiagnostic diagnostic : findings) {
    System.err.printf("[%s] %s [%s: %s]: %s%n",
        diagnostic.ruleId(),
        diagnostic.className(),
        diagnostic.subjectType(),
        diagnostic.subjectName(),
        diagnostic.message());
}
```

With the Hibernate providers, `JPQL001` and `JPQL002` default to `ERROR`, while `JPQL003` defaults to `WARNING`. The first two report query translation and stored-procedure metadata resolution failures; `JPQL003` reports parameter names that do not follow the provider's camelCase convention. When no `@NamedQuery` or `@NamedStoredProcedureQuery` declarations are present on the configured entities, the Hibernate linters short-circuit before bootstrapping Hibernate. Stored-procedure linting validates declaration metadata and parameter naming without opening a session or checking database-side procedure existence. Provider bootstrap failures may throw instead of producing diagnostics. Mapping a rule to `LintSeverity.OFF` suppresses its findings but does not guarantee that its validation is skipped. Factory settings configure the provider; the `lint` overload configures per-rule reporting.

### 5. Validate named queries & stored procedures

Use `NamedObjectParserFactory.newNamedObjectParserFactory(String)` to resolve the factory matching the JPA specification version, then create a `NamedObjectParser` to validate named queries and stored procedures against entity models:

```java
import persistence.tools.NamedObjectDescriptor;
import persistence.tools.NamedObjectParser;
import persistence.tools.spi.NamedObjectParserFactory;

NamedObjectParserFactory factory = NamedObjectParserFactory.newNamedObjectParserFactory("3.1");

// Optional: customize provider settings (merged over predefined offline defaults)
Map<String, Object> settings = Map.of(
    "hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect"
);

try (NamedObjectParser parser = factory.newNamedObjectParser(entityClassNames, settings)) {
    // Validate a named JPQL query
    NamedObjectDescriptor queryDescriptor = parser.parseQuery(
        "Order.findByStatus",
        "SELECT o FROM Order o WHERE o.status = :status");

    // Validate a named stored procedure declaration
    NamedObjectDescriptor procDescriptor = parser.parseStoredProcedure(
        "Order.archiveOldOrders",
        "sp_archive_orders",
        Set.of("cutoffDate", "archiveTable"));
}
```

> **Note:** `NamedObjectParser` implements `AutoCloseable`. Always use try-with-resources to ensure underlying provider resources and registries are properly released. See the [Hibernate ORM 6 API Docs](https://jpersist.org/tools/hibernate-orm/api/latest/) or [Hibernate 5 API Docs](https://jpersist.org/tools/hibernate/api/latest/) for full details on default, overridable, and enforced settings.

`NamedObjectParser` parses an individual named object and returns a `NamedObjectDescriptor`; it is separate from `NamedQueryLinter`, which reports rule-based `LintDiagnostic` findings. The Hibernate named-query linters use Hibernate's native query and procedure APIs rather than this parser. Parsing or linting a stored-procedure declaration does not verify the existence or behavior of the database-side procedure.

### 6. Validate persistence schema against a live database

Use `SchemaValidatorFactory.newSchemaValidatorFactory(String)` to obtain the factory, then create a `SchemaValidator` to compare the entity metamodel against a live database schema:

```java
import persistence.tools.SchemaValidator;
import persistence.tools.spi.SchemaValidatorFactory;

SchemaValidatorFactory factory = SchemaValidatorFactory.newSchemaValidatorFactory("3.1");

// Optional: customize provider settings (merged with defaults and JDBC connection properties)
Map<String, Object> settings = Map.of(
    "hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect",
    "hibernate.default_schema", "public"
);

SchemaValidator validator = factory.newSchemaValidator(entityClassNames, settings);

validator.validateSchema(Map.of(
    "driver",   "org.postgresql.Driver",
    "url",      "jdbc:postgresql://localhost:5432/mydb",
    "username", "sa",
    "password", "secret"
));
```

### 7. Export offline DDL schema scripts

Use `SchemaExporterFactory.newSchemaExporterFactory(String)` to obtain the factory matching the JPA specification version, then create a `SchemaExporter` to generate offline DDL scripts directly from entity mappings without requiring a live database connection:

```java
import persistence.tools.SchemaExporter;
import persistence.tools.spi.SchemaExporterFactory;

SchemaExporterFactory factory = SchemaExporterFactory.newSchemaExporterFactory("3.1");

// Optional: customize provider settings (e.g. SQL dialect, formatting, statement delimiter)
Map<String, Object> settings = Map.of(
    "hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect",
    "hibernate.format_sql", "true",
    "hibernate.hbm2ddl.delimiter", ";"
);

SchemaExporter exporter = factory.newSchemaExporter(entityClassNames, settings);

// Export CREATE, DROP, or BOTH DDL statements to a File, OutputStream, or Writer
exporter.export(SchemaExporter.Action.CREATE, new File("build/schema/create-schema.sql"));
exporter.export(SchemaExporter.Action.DROP, new File("build/schema/drop-schema.sql"));
```

#### Modular Cross-Project DDL Export

In multi-module and cross-project architectures where entity classes in one module reference entities defined in another module or shared library, exporters support modular schema generation. Pass owned entity class names along with external referenced entity class names so that cross-module associations and foreign keys are fully resolved in the persistence metamodel, while restricting generated DDL statements strictly to the target module's owned entities (excluding tables belonging to external referenced entities):

```java
SchemaExporterFactory factory = SchemaExporterFactory.newSchemaExporterFactory("3.1");

List<String> ownedEntities = List.of(
    "com.example.order.model.Order",
    "com.example.order.model.OrderItem"
);
List<String> referencedEntities = List.of(
    "com.example.customer.model.Customer"
);

// Register both owned and referenced entities, restricting emitted DDL strictly to owned tables
SchemaExporter exporter = factory.newSchemaExporter(
    ownedEntities,
    referencedEntities,
    Map.of(
        "hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect",
        "hibernate.format_sql", "true"
    )
);

// Exports DDL only for Order and OrderItem (and owned join/collection tables), excluding Customer
exporter.export(SchemaExporter.Action.CREATE, new File("build/schema/order-schema.sql"));
```

> **Tip:** Refer to the [Hibernate ORM 6 API Docs](https://jpersist.org/tools/hibernate-orm/api/latest/) and [Hibernate 5 API Docs](https://jpersist.org/tools/hibernate/api/latest/) for the complete configuration reference and precedence rules.

All factory methods accept JPA version strings (`"2.0"` – `"2.2"` for legacy `javax`, `"3.0"` – `"3.2"` for `jakarta`) and resolve the matching registered provider via Java's `ServiceLoader` API. Overloaded factory methods accepting explicit `ClassLoader` and `ModuleLayer` parameters are available for advanced and custom modular runtime environments.

> **Tip:** You can also use the generic entry point `PersistenceLinterFactory.newPersistenceLinterFactory(jpaVersion, factoryClass)` to discover any `PersistenceLinterFactory` subtype by version.

---

## 🔄 4.4.0 API Migration Notes

- `LintDiagnostic.attributeName()` has been replaced by `subjectType()` and `subjectName()`. Update callers to use both components; the subject name's meaning depends on the provider and rule. For example, Hibernate parameter findings use `PARAMETER`, store the enclosing query or procedure name as `subjectName`, and identify the parameter in the message.
- `EntityModelLinter` and the new `NamedQueryLinter` both provide `lint(Map<String, LintSeverity>)` for per-rule severity overrides. An empty or `null` map leaves defaults in effect; mapping a rule to `LintSeverity.OFF` suppresses its findings.
- `NamedQueryLinter` and `NamedQueryLinterFactory` are new in this release. Include a provider module matching the JPA namespace/version to discover and use the linter; rule catalogs and checks remain provider-specific.

---

## 🧩 Java Platform Module System (JPMS) Integration

All **Persistence Tools Libraries** provide native support for the Java Platform Module System (JPMS) with explicit `module-info.java` descriptors, ensuring strong encapsulation and compile-time boundary enforcement.

### 1. Module Identifiers

| Project / Artifact | JPMS Module Name |
|:---|:---|
| `persistence-tools-api` | `io.github.jpersist.tools.api` |
| `hibernate-base-persistence-tools` | `io.github.jpersist.tools.hibernate.base` |
| `hibernate-orm-persistence-tools` | `io.github.jpersist.tools.hibernate.orm` |
| `hibernate-persistence-tools` | `io.github.jpersist.tools.hibernate` |

When building a modular application or tool, declare a dependency on the core API module:

```java
module com.example.myapp {
    requires io.github.jpersist.tools.api;
}
```

*Concrete provider implementations are fully decoupled and automatically discovered at runtime via `ServiceLoader`.*

### 2. Deep Reflection Boundaries (`opens` Directives)

Because Hibernate inspects entity fields and properties using deep reflection during validation and enhancement, entity packages in modular applications must be opened to the active provider module:

#### For Jakarta Persistence (JPA 3.x / Hibernate 6)
```java
module com.example.myapp {
    requires io.github.jpersist.tools.api;

    // Open entity packages to allow Hibernate ORM 6 reflective metadata access
    opens com.example.myapp.domain to io.github.jpersist.tools.hibernate.orm;
}
```

#### For Legacy Persistence (JPA 2.x / Hibernate 5)
```java
module com.example.myapp {
    requires io.github.jpersist.tools.api;

    // Open entity packages to allow Hibernate 5 reflective metadata access
    opens com.example.myapp.domain to io.github.jpersist.tools.hibernate;
}
```

---

## 🏗️ Architecture

```
persistence-tools-api  (Vendor-Agnostic SPI & Public Contracts)
 ├── persistence.tools
 │    ├── Enhancer                          — bytecode enhancement contract
 │    ├── EntityModelLinter                 — entity class linting contract
 │    ├── NamedQueryLinter                  — named query & stored procedure linting contract
 │    ├── LintDiagnostic                    — immutable diagnostic finding record
 │    ├── LintSeverity                      — diagnostic severity level (ERROR, WARNING, INFO, OFF)
 │    ├── LintSubjectType                   — diagnostic subject classification enum
 │    ├── NamedObjectParser                 — named query & stored procedure parser (AutoCloseable)
 │    ├── NamedObjectDescriptor             — immutable metadata result for parsed objects
 │    ├── NamedObjectType                   — QUERY or STORED_PROCEDURE
 │    ├── SchemaExporter                    — offline DDL schema export contract
 │    ├── SchemaValidator                   — database schema validation contract
 │    └── PersistenceLinter                 — root marker interface for linting operations
 └── persistence.tools.spi
      ├── PersistenceServiceProvider        — root SPI; version-to-namespace mapping & ServiceLoader discovery
      ├── PersistenceLinterFactory          — generic base linter factory
      ├── EntityModelLinterFactory          — factory SPI for EntityModelLinter
      ├── NamedQueryLinterFactory           — factory SPI for NamedQueryLinter
      ├── NamedObjectParserFactory          — factory SPI for NamedObjectParser
      ├── SchemaValidatorFactory            — factory SPI for SchemaValidator
      ├── SchemaExporterFactory             — factory SPI for SchemaExporter
      └── EnhancerProvider                  — factory SPI for Enhancer

hibernate-base-persistence-tools  (Shared Hibernate Infrastructure)
 └── hibernate.base.persistence.tools
      ├── AbstractEntityModelLinter         — template class for structural and reflective entity linting
      ├── AbstractNamedQueryLinter          — template class for named query and procedure linting
      ├── EntityLintRule                    — standard catalog of JPA diagnostic rules and severities
      ├── QueryLintRule                     — standard catalog of JPQL/procedure diagnostic rules and severities
      ├── HibernateEnhancerOption           — standardized enhancement configuration option keys
      └── HibernateUtil                     — settings merging, severity overrides, DDL writers & ClassLoader utilities

hibernate-orm-persistence-tools  (Reference Implementation — "jakarta" namespace / Hibernate ORM 6)
 ├── hibernate.jakarta.persistence.tools.provider
 │    ├── HibernatePersistenceServiceProvider
 │    ├── HibernatePersistenceLinterFactory
 │    ├── HibernateEntityModelLinterFactory
 │    ├── HibernateNamedQueryLinterFactory
 │    ├── HibernateNamedObjectParserFactory
 │    ├── HibernateSchemaValidatorFactory
 │    ├── HibernateSchemaExporterFactory
 │    └── HibernateEnhancerProvider
 ├── hibernate.jakarta.persistence.tools
 │    ├── HibernateEntityModelLinter        — Jakarta entity model linting
 │    ├── HibernateNamedQueryLinter         — Hibernate 6 native query & procedure linting
 │    ├── HibernateSchemaExporter           — Hibernate 6 offline DDL schema generation
 │    ├── HibernateNamedObjectParser        — SQM-based query validation
 │    ├── HibernateSchemaValidator          — Hibernate 6 schema validation
 │    └── HibernateEnhancer                 — Hibernate 6 bytecode enhancement
 └── hibernate.jakarta.persistence.tools.internal
      └── NoOpConnectionProvider            — offline connection provider suppressing HHH000181 logs

hibernate-persistence-tools  (Reference Implementation — "javax" namespace / Hibernate 5)
 ├── hibernate.javax.persistence.tools.provider
 │    ├── HibernatePersistenceServiceProvider
 │    ├── HibernatePersistenceLinterFactory
 │    ├── HibernateEntityModelLinterFactory
 │    ├── HibernateNamedQueryLinterFactory
 │    ├── HibernateNamedObjectParserFactory
 │    ├── HibernateSchemaValidatorFactory
 │    ├── HibernateSchemaExporterFactory
 │    └── HibernateEnhancerProvider
 ├── hibernate.javax.persistence.tools
 │    ├── HibernateEntityModelLinter        — JPA 2.x entity model linting
 │    ├── HibernateNamedQueryLinter         — Hibernate 5 AST query & procedure linting
 │    ├── HibernateSchemaExporter           — Hibernate 5 offline DDL schema generation
 │    ├── HibernateNamedObjectParser        — AST-based query validation
 │    ├── HibernateSchemaValidator          — Hibernate 5 schema validation
 │    └── HibernateEnhancer                 — Hibernate 5 bytecode enhancement
 └── hibernate.javax.persistence.tools.internal
      └── NoOpConnectionProvider            — offline connection provider suppressing HHH000181 logs

persistence-tools-bom  (Bill of Materials)
 └── Aligns versions of all API, base, and Hibernate provider modules
```

---

## 📖 API Reference

Browse the full API documentation online:

- **[Core API Reference (Vendor-Agnostic)](https://jpersist.org/tools/specifications/api/latest/)** — Native JPMS modular documentation for `persistence-tools-api` (`io.github.jpersist.tools.api`).
- **[Hibernate ORM 6 Suite (Jakarta Persistence)](https://jpersist.org/tools/hibernate-orm/api/latest/)** — Native JPMS modular documentation for `hibernate-orm-persistence-tools` (`io.github.jpersist.tools.hibernate.orm`).
- **[Hibernate 5 Suite (Legacy Persistence)](https://jpersist.org/tools/hibernate/api/latest/)** — Native JPMS modular documentation for `hibernate-persistence-tools` (`io.github.jpersist.tools.hibernate`).

To generate the documentation locally, execute the Gradle tasks from the project root or the `libraries` directory:

```bash
# Generate all documentation variants
./gradlew :libraries:aggregateAllJavadocs
```

Or generate individual documentation suites independently:

```bash
# Core vendor-agnostic API Javadoc (build/docs/javadoc/specifications/)
./gradlew :libraries:aggregateApiJavadoc

# Hibernate ORM 6 Jakarta reference implementation Javadoc (build/docs/javadoc/hibernate-orm/)
./gradlew :libraries:aggregateModernHibernateJavadoc

# Hibernate 5 Legacy reference implementation Javadoc (build/docs/javadoc/hibernate/)
./gradlew :libraries:aggregateLegacyHibernateJavadoc
```

---

## 📌 Requirements

- **Java:** JDK 17 or higher
- **Gradle:** 7.4+ or 8.x+ / 9.x+

## 📄 License

Distributed under the Apache License 2.0. See the [LICENSE](../LICENSE.txt) file for more information.
