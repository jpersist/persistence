# 🧩 JPersist Gradle Suite — Real-World Framework Examples

This directory contains runnable, end-to-end sample projects demonstrating how **JPersist Gradle Suite Plugins (`1.12.0+`, aligned with `persistence-tools-bom:4.4.1`)** integrate seamlessly with **Spring Boot** and **Quarkus** (both JVM and GraalVM Native Image) under **Gradle Configuration Cache** and **Gradle Build Cache**.

## 📊 Showcase Matrix

| Example | Framework & Runtime | JPersist Plugin | Key Capabilities Demonstrated |
| :--- | :--- | :--- | :--- |
| **[`spring-boot-hibernate`](./spring-boot-hibernate)** | Spring Boot 3.4 + Hibernate 6 | `io.github.jpersist.hibernate-persistence` | • Auto-generated `persistence.xml` (`orders-pu`)<br>• In-place build-time bytecode enhancement (`HibernateEnhanceAction` for dirty tracking & `@Basic(fetch = FetchType.LAZY)` on `@Lob`)<br>• Cacheable compile-time SQM `@NamedQuery` linting (`lintNamedQueries`) & entity model anti-pattern linting (`lintEntityModel`) |
| **[`quarkus-hibernate-native`](./quarkus-hibernate-native)** | Quarkus 3.27 + `quarkus-hibernate-orm` (Native Container) | `io.github.jpersist.jpa` | • Pairing JPersist's build-time checks with Quarkus's native Hibernate extension<br>• Offline schema validation (`validatePersistenceSchema`) & multi-dialect offline SQL DDL generation (`generatePersistenceDDL` with custom delimiters & headers)<br>• Compile-time JPQL/HQL linting (`lintNamedQueries`, `JPQL001`–`JPQL003`) & entity model linting (`lintEntityModel`, `JPA001`–`JPA007`) with JSON & SARIF 2.1.0 reports<br>• `@QuarkusIntegrationTest` native container verification |
| **[`quarkus-eclipselink-native`](./quarkus-eclipselink-native)** | Quarkus 3.27 + EclipseLink 4.0 (Native Container) | `io.github.jpersist.eclipse-persistence` | • Running EclipseLink 4 in GraalVM Native Image (where Quarkus lacks an official extension)<br>• In-place static weaving (`EclipseWeaveAction`) without a runtime `-javaagent`<br>• Auto-generated GraalVM `reflect-config.json` and `resource-config.json` (`generateJPAGraalVMMetadata` covering `persistence.xml`, `orm.xml`, `<mapping-file>`, and entity `.class` resources) |

---

## ✨ Highlighted Capabilities (`1.10.0` – `1.12.0`)

* **Multi-Dialect Offline SQL DDL Generation (`generatePersistenceDDL`):** Generate `create`, `drop`, or combined SQL scripts across multiple target dialects (`postgres`, `h2`, `mysql`, `oracle`, `sqlserver`, etc.) at build time with cross-module `<jar-file>` resolution and customizable statement delimiters and header comments—without a live database connection.
* **Compile-Time JPA Entity Model & Named Query Linters (`lintEntityModel` & `lintNamedQueries`):** Cacheable build-time static analysis detecting JPA entity anti-patterns (`JPA001`–`JPA007`) and JPQL/stored-procedure defects (`JPQL001`–`JPQL003`) with `includedRules`/`excludedRules` filtering, per-rule severity overrides (`ERROR`, `WARNING`, `INFO`, `OFF`), JSON reports, and SARIF 2.1.0 diagnostics (`build/reports/persistence/*.sarif`).
* **Complete GraalVM Reachability Metadata (`generateJPAGraalVMMetadata`):** Generates both `reflect-config.json` and `resource-config.json` (registering `META-INF/persistence.xml`, `META-INF/orm.xml`, `<mapping-file>` descriptors, and managed entity `.class` resources) for zero-manual-config native image builds.
* **Gradle Build Cache & Configuration Cache Ready:** Cacheable tasks (`@CacheableTask`) across `lintNamedQueries`, `lintEntityModel`, `generateJPAGraalVMMetadata`, and `generatePersistenceDDL` with full Configuration Cache compatibility.

---

## 🚀 Quick Start

Each example is a standalone Gradle build targeting **Java 21** with **Gradle Configuration Cache** support. You can run them individually or invoke tasks from the composite root (`examples/settings.gradle.kts`).

### 1. Spring Boot 3 + Hibernate Bytecode Enhancement
```bash
cd spring-boot-hibernate
./gradlew check --configuration-cache
```

### 2. Quarkus + Hibernate ORM (JVM & Native Container)
```bash
cd quarkus-hibernate-native
./gradlew check --configuration-cache

# Optional: Build and test GraalVM Native container (requires Docker/Podman)
./gradlew quarkusIntTest \
  -Dquarkus.native.enabled=true \
  -Dquarkus.package.jar.enabled=false \
  -Dquarkus.native.container-build=true \
  -Dquarkus.container-image.build=true \
  -Dquarkus.docker.dockerfile-native-path=src/main/docker/Dockerfile.native-micro
```

### 3. Quarkus + EclipseLink 4 (JVM & Native Container)
```bash
cd quarkus-eclipselink-native
./gradlew check --configuration-cache

# Optional: Build and test GraalVM Native container (requires Docker/Podman)
./gradlew quarkusIntTest \
  -Dquarkus.native.enabled=true \
  -Dquarkus.package.jar.enabled=false \
  -Dquarkus.native.container-build=true \
  -Dquarkus.container-image.build=true \
  -Dquarkus.docker.dockerfile-native-path=src/main/docker/Dockerfile.native-micro
```
