# 📋 Changelog

All notable changes to the **JPersist Gradle Suite Plugins** are documented in this file.

## v1.12.0 - 2026-12-15

### 📦 Released Plugin Version
* **JPersist Gradle Suite Plugins:** `1.12.0` (aligned with `persistence-tools-bom:4.4.1`)

### 🚀 New Features
* **SARIF 2.1.0 Diagnostic Reports & Per-Rule Severity Overrides (`LinterExtension`):** Added SARIF 2.1.0 report output (`build/reports/persistence/lintEntityModel.sarif` and `lintNamedQueries.sarif`, controlled via `sarifEnabled = true`) alongside JSON reports for GitHub Code Scanning and IDE inline annotations, and introduced `severityOverrides` / `severity(ruleId, level)` (`ERROR`, `WARNING`, `INFO`, `OFF`) across both entity model (`JPA001`–`JPA007`) and named query (`JPQL001`–`JPQL003`) linters ([#198](https://github.com/jpersist/persistence/issues/198)).
* **Additive `<class>` Merging & Explicit DSL `className` Declarations (`PersistenceUnitExtension`):** Added `classNames` / `className(...)` / `classNames(...)` DSL helpers and updated `AbstractDescriptorProcessorDelegate` to merge existing template `<class>` entries, explicit DSL `classNames`, and ASM-discovered managed classes into a deduplicated, alphabetically sorted `<class>` list ([#196](https://github.com/jpersist/persistence/issues/196)).
* **Configurable SQL Statement Delimiter & Header Comment (`DDLExtension` & `DDLActionSpec`):** Added optional `delimiter` (e.g., `';'`, `'/'`, `'GO'`) and `headerComment` properties globally on `DDLExtension` and per action on `DDLActionSpec` (with action-level overrides taking precedence) via `PersistenceDDLPostProcessAction` ([#199](https://github.com/jpersist/persistence/issues/199)).

### 🔄 Improvements & Refactoring
* **Optional Persistence Unit `transactionType` (`PersistenceUnitExtension`):** Removed the default `"RESOURCE_LOCAL"` convention from `PersistenceUnitExtension.transactionType` so `transaction-type` is emitted only when explicitly configured via DSL or preserved from an existing template descriptor, allowing Jakarta EE and container environments to default to `JTA` cleanly ([#195](https://github.com/jpersist/persistence/issues/195)).
* **Flattened `DDLExtension` Action Specs (`DDLActionContainer`):** Moved `actionSpecs` directly onto `DDLExtension` and extracted an `ObjectFactory`-managed `DDLActionContainer` so `create`, `drop`, and `both` blocks remain scoped inside `ddl { actions { ... } }` without a nested `Actions` inner class ([#197](https://github.com/jpersist/persistence/issues/197)).
* **Persistence Tools `4.4.1` & Unified Lint Pipeline (`AbstractLintTask` & `AbstractLintWorker`):** Upgraded the default `persistence-tools` baseline to `4.4.1` (inheriting zero-bootstrap query declaration scanning that skips Hibernate `SessionFactory` startup when no `@NamedQuery` or `@NamedStoredProcedureQuery` annotations exist), migrated `LintNamedQueries` to the unified `NamedQueryLinter` SPI (`subjectType` / `subjectName`), consolidated shared task/worker logic with cross-module `jarFile` `referencedEntityClasses` resolution into `AbstractLintTask`, `AbstractLintWorker`, `LintSarifReportAction`, and `LintFailureCheckAction`, and updated `JPMSWorkerSupport` to open user module packages to `org.hibernate.orm.core` and `ALL-UNNAMED`.

### 🛠️ Tests & Documentation
* **Functional Test Coverage & User Guides:** Added Spock functional test coverage for optional `transactionType`, sorted additive `<class>` merging, custom DDL `delimiter` and `headerComment` formatting, SARIF 2.1.0 diagnostic reports, and per-rule `severityOverrides`, and updated the AsciiDoc user guides (with SVG favicon) and Groovydoc overview for `v1.12.0` ([#200](https://github.com/jpersist/persistence/issues/200)).

## v1.11.0 - 2026-12-07

### 📦 Released Plugin Version
* **JPersist Gradle Suite Plugins:** `1.11.0` (aligned with `persistence-tools-bom:4.3.0`)

### 🚀 New Features
* **Cross-Module Offline SQL DDL Generation (`jarFile` Dependencies):** Extended `GeneratePersistenceDDL` and `SchemaExportWorker` to scan resolved `<jar-file>` dependencies via ASM bytecode inspection and pass external referenced entity class names into `SchemaExporterFactory.newSchemaExporter(ownedEntities, referencedEntities, settings)`. Foreign key relationships targeting external persistence modules now resolve cleanly while generated DDL scripts remain strictly scoped to the target module's own tables ([#191](https://github.com/jpersist/persistence/issues/191)).

### 🐛 Bug Fixes
* **Conditional `META-INF/persistence.xml` Registration in GraalVM `resource-config.json`:** Replaced `mappingFiles` with `resourceFiles` on `GenerateJPAGraalVMMetadata` (retaining `mappingFiles` as `@Deprecated` with convention delegation) and updated `JakartaPersistencePlugin` to emit `META-INF/persistence.xml` (alongside `META-INF/orm.xml` and `<mapping-file>` entries) only when enabled persistence units are configured or a template descriptor exists on disk, preventing invalid descriptor entries in entity-only library JARs ([#191](https://github.com/jpersist/persistence/issues/191)).

### 🛠️ Build, Tests & Documentation
* **Persistence Tools `4.3.0` Alignment & Functional Test Coverage:** Upgraded the default `persistence-tools` baseline to `4.3.0` and added Spock functional tests verifying cross-module `<jar-file>` DDL script isolation, build cache restoration (`FROM-CACHE`), and GraalVM `resource-config.json` generation for entity-only library modules ([#190](https://github.com/jpersist/persistence/issues/190), ([#193](https://github.com/jpersist/persistence/issues/193))).

## v1.10.0 - 2026-12-04

### 📦 Released Plugin Version
* **JPersist Gradle Suite Plugins:** `1.10.0` (aligned with `persistence-tools-bom:4.2.0`)

### 🚀 New Features
* **Multi-Dialect Offline SQL DDL Generation (`generatePersistenceDDL`):** Added `DDLExtension` and `DDLActionSpec` (`persistence.<sourceSet>.ddl`) supporting multi-dialect target sets (`dialects`), custom root output directories (`outputDir`), optional relative subdirectories (`baseDir`), per-action configurations (`actions { create { ... }; drop { ... }; both { ... } }`), and hierarchical vendor settings merging. Registered the lifecycle aggregator task `generatePersistenceDDL` alongside dynamic cacheable subtasks (`generate<Dialect><Action>PersistenceDDL`) backed by `SchemaExportWorker` and the `SchemaExporter` SPI, with automatic shorthand dialect alias resolution (`postgres`, `postgresql`, `oracle`, `h2`, `mysql`, `mariadb`, `sqlserver`, `db2`, `hsqldb`, `derby`) for both Hibernate 5 and Hibernate ORM 6 ([#174](https://github.com/jpersist/persistence/issues/174)).
* **Compile-Time JPA Entity Model Linter (`lintEntityModel`):** Added cacheable `LintEntityModel` task and isolated `EntityModelLintWorker` delegating to the `EntityModelLinter` SPI across ClassLoader and JPMS module layers, wired into Gradle's `check` lifecycle. Extended `LinterExtension` with `includedRules` and `excludedRules` properties to selectively enforce or suppress entity model lint rule IDs (`JPA001`–`JPA007`) and emit structured JSON diagnostic reports (`build/reports/persistence/lintEntityModel-report.json`) ([#175](https://github.com/jpersist/persistence/issues/175)).
* **GraalVM `resource-config.json` Metadata Generation:** Extended `GenerateJPAGraalVMMetadata` to generate `resource-config.json` registering `META-INF/persistence.xml`, auto-detected `META-INF/orm.xml` descriptors, explicit `<mapping-file>` resources, and discovered managed entity `.class` resources alongside `reflect-config.json` ([#176](https://github.com/jpersist/persistence/issues/176)).
* **Runtime Persistence Tools Version Override:** Added support for overriding the Persistence Tools BOM version via Gradle property (`-Pjpersist.persistence.tools.version`) or JVM system property (`-Djpersist.persistence.tools.version`), defaulting to the `4.2.0` baseline embedded in `persistence-plugin-info.properties` ([#173](https://github.com/jpersist/persistence/issues/173)).

### 🐛 Bug Fixes
* **Property Convention Cycle Fix:** Resolved a bi-directional property convention cycle in `GenerateJPAGraalVMMetadata` between `reflectConfigFile` and the deprecated `outputFile` ([#176](https://github.com/jpersist/persistence/issues/176)).

### 🔄 Refactoring & Improvements
* **Build Cache Enablement (`@CacheableTask`):** Enabled local and remote Gradle Build Cache support across `LintNamedQueries`, `LintEntityModel`, `GenerateJPAGraalVMMetadata`, and `GeneratePersistenceDDL` ([#174](https://github.com/jpersist/persistence/issues/174), [#175](https://github.com/jpersist/persistence/issues/175), [#176](https://github.com/jpersist/persistence/issues/176)).
* **Full-Model Deterministic Passes & Unified Lint Reports:** Removed redundant `InputChanges` delta tracking from `GenerateJPAGraalVMMetadata`, `LintNamedQueries`, and `ValidatePersistenceSchema` in favor of deterministic full-model passes backed by Gradle's `UP-TO-DATE` and Build Cache checks, and unified `LintNamedQueriesWorker`'s JSON diagnostic report output with `EntityModelLintWorker`.
* **Targeted JPMS `--add-opens` Directives:** Refined `JPMSWorkerSupport` to target the active Hibernate provider module (`io.github.jpersist.tools.hibernate` vs `io.github.jpersist.tools.hibernate.orm`) based on the configured JPA specification version.

### 🛠️ Build, Tests & Documentation
* **Functional Test Suites & Documentation Updates:** Added Spock functional tests verifying multi-dialect offline DDL generation, entity model anti-pattern linting with rule filtering, GraalVM `resource-config.json` output, and `FROM-CACHE` build cache restoration, alongside updated AsciiDoc user guides and Groovydoc overviews ([#174](https://github.com/jpersist/persistence/issues/174), [#175](https://github.com/jpersist/persistence/issues/175), [#176](https://github.com/jpersist/persistence/issues/176), [#177](https://github.com/jpersist/persistence/issues/177)).

## v1.9.2 - 2026-11-30

### 📦 Released Plugin Version
* **JPersist Gradle Suite Plugins:** `1.9.2` (aligned with `persistence-tools-bom:4.1.0`)

### 🚀 New Features
* **In-Place Bytecode Enhancement & Static Weaving via Compilation Actions:** Replaced separate post-compile enhancement and weaving tasks with Gradle Configuration Cache-compliant `Action<Task>` implementations (`HibernateEnhanceAction`, `EclipseWeaveAction`, and `OpenJPAEnhanceAction`) attached directly to `JavaCompile.doLast`. Bytecode transformations modify compiled `.class` files in place within the Java compilation destination directory, ensuring test classpaths, JAR archives, application execution, and downstream subprojects automatically consume enhanced and woven classes without separate output directories or duplicate class exclusions. Standalone enhancement/weaving tasks (`HibernateEnhancementTask`, `EclipseWeaveTask`, and `OpenJPAEnhanceTask`) are now deprecated ([#180](https://github.com/jpersist/persistence/issues/180)).
* **Source-Based JPA Entity Discovery:** Refactored `JakartaPersistencePlugin` to discover JPA entity classes directly from Java source files (`sourceFiles`) instead of scanning compiled bytecode outputs. This removes `compileJava` task ordering constraints, prevents execution-time `Project` captures, and enables template-free descriptor generation to execute prior to compilation ([#179](https://github.com/jpersist/persistence/issues/179)).
* **Custom EclipseLink Modelgen Processor Options:** Added an `options` property (`MapProperty<String, String>`) and an `option(String, String)` DSL helper to `JpaModelgenExtension`, allowing custom compiler arguments (e.g. `-Aeclipselink.canonicalmodel.subpackage.provider=true`) to be passed to EclipseLink's `CanonicalModelProcessor` lazily via `CommandLineArgumentProvider`.

### 🐛 Bug Fixes
* **Worker Classpath Visibility for Compile-Only Woven Interfaces:** Included `sourceSet.compileClasspathConfigurationName` alongside `runtimeClasspathConfigurationName` in `ValidatePersistenceSchema` and `LintNamedQueries` task classpaths so compile-only persistence provider interfaces woven into entities (such as EclipseLink `PersistenceWeaved`) are visible inside isolated workers while preserving thin archives.

### 🔄 Refactoring & Improvements
* **Pre-Compilation Descriptor Generation Lifecycle:** Configured `compileJava` to depend on `processPersistenceDescriptor` and `processResources` across all plugins, guaranteeing generated or merged `persistence.xml` descriptors are available in processed resources prior to Java compilation and annotation processing (eliminating manual `persistence.xml` template requirements for EclipseLink static metamodel generation).
* **Refined Task Dependencies & Dynamic Skipping:** Updated `ValidatePersistenceSchema` and `LintNamedQueries` tasks to depend on `sourceSet.classesTaskName` so schema validation and query linting execute against enhanced and woven bytecode. Configured `GenerateJPAGraalVMMetadata` and `LintNamedQueries` to automatically skip execution when no JPA entities are discovered in the project.
* **Configuration Cache Safety & Project Reference Elimination:** Replaced execution-time `Project` references (`project.copy`, `project.files`, and `project.provider`) in enhancement/weaving actions and tasks with injected Gradle services (`FileSystemOperations`, `ExecOperations`, and `ObjectFactory`), and replaced eager provider wrappers with lazy property mappings ([#179](https://github.com/jpersist/persistence/issues/179)).

### 🛠️ Build, Tests & Documentation
* **Functional Test Suites & Documentation Updates:** Updated Spock functional test fixtures, AsciiDoc user guide, and Groovydoc overviews to document in-place compilation actions, template-free descriptor generation, and modelgen options across example projects and plugin modules.

## v1.9.1 - 2026-11-19

### 📦 Released Plugin Version
* **JPersist Gradle Suite Plugins:** `1.9.1` (aligned with `persistence-tools-bom:4.1.0`)

### 🐛 Bug Fixes
* **Deferred Persistence Tools Resolution for Legacy JPA:** Wrapped `JakartaPersistencePlugin.resolvePersistenceToolsFiles` calls inside lazy `project.provider` blocks across `HibernateEnhancementPlugin`, `ValidatePersistenceSchema`, and `LintNamedQueries` so user-configured legacy JPA versions (`2.x`) are captured after build script evaluation when no template `persistence.xml` is present ([#165](https://github.com/jpersist/persistence/issues/165)).
* **Detached H2 Driver Resolution Scope:** Switched H2 dependency resolution in `JakartaPersistencePlugin` from `project.buildscript.configurations` to `project.configurations.detachedConfiguration`, preventing missing repository errors in subprojects applying plugins via imperative `apply plugin:` syntax ([#166](https://github.com/jpersist/persistence/issues/166)).

## v1.9.0 - 2026-11-18

### 📌 Released Plugin Version
* **JPersist Gradle Suite Plugins:** `1.9.0` (aligned with `persistence-tools-bom:4.1.0`)

### 🚀 New Features
* **JPMS Module-Path Execution Isolation (`JPMSWorkerSupport`):** Added automatic detection of modular Java projects (`module-info.class`) across `hibernateEnhanceClasses`, `validatePersistenceSchema`, and `lintNamedQueries`. Modular source sets now execute inside an isolated forked JVM process (`processIsolation`) configured with `--module-path`, `--add-modules`, dynamic `--add-opens` directives for Hibernate persistence tools, and bootstrap worker bridges, while non-modular projects retain fast in-process `classLoaderIsolation` ([#150](https://github.com/jpersist/persistence/issues/150)).
* **Custom Provider Settings in Linter & Schema Validation DSLs:** Added `@Input @Optional MapProperty<String, Object> getSettings()` to `LinterExtension` (`persistence.main.linter.settings`) and `ValidationExtension` (`persistence.main.validation.settings`), forwarding vendor-specific properties (such as target SQL dialects, compliance flags, naming strategies, or `hibernate.default_schema`) into `NamedObjectParserFactory` and `SchemaValidatorFactory` ([#163](https://github.com/jpersist/persistence/issues/163)).

### 🐛 Bug Fixes
* **Worker Classpath & Bytecode Filtering:** Filtered non-JPA classes during named query linting and switched worker classpaths to `runtimeClasspath` to prevent dependency resolution conflicts during build-time validation.

### 🔄 Refactoring & Dependency Alignment
* **Persistence Tools `4.1.0` & BOM Alignment:** Upgraded plugin dependencies to `persistence-tools-bom:4.1.0` and `persistence-tools-api:4.1.0`, aligning Hibernate provider artifact coordinates (`hibernate-persistence-tools`, `hibernate-orm-persistence-tools`) across `JakartaPersistencePlugin` ([#148](https://github.com/jpersist/persistence/issues/148), [#163](https://github.com/jpersist/persistence/issues/163)).
* **SPI Worker Actions & Service Resolution:** Migrated worker actions (`LintNamedQueriesWorker`, `SchemaValidationWorker`, `HibernateEnhancementWorker`) to the `persistence.tools` `4.x` SPI contracts and centralized service discovery across JPMS boot layers and context classloaders via `PersistenceServiceResolver` ([#149](https://github.com/jpersist/persistence/issues/149)).

### 🛠️ Build, Tests & Documentation
* **Modular TestKit Functional Suites:** Added Spock functional tests verifying JPMS worker `processIsolation` as well as end-to-end propagation of `linter.settings` and `validation.settings` under Gradle Configuration Cache ([#151](https://github.com/jpersist/persistence/issues/151), [#163](https://github.com/jpersist/persistence/issues/163)).
* **User Guide & Groovydoc Overviews:** Documented JPMS hybrid worker execution and custom provider `settings` properties with Groovy and Kotlin DSL examples in `configuration.adoc`, `jakarta-plugin.adoc`, `README.md`, and `overview.html` ([#151](https://github.com/jpersist/persistence/issues/151), [#163](https://github.com/jpersist/persistence/issues/163)).
