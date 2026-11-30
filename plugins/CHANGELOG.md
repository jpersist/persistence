# 📋 Changelog

All notable changes to the **JPersist Gradle Suite Plugins** are documented in this file.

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
