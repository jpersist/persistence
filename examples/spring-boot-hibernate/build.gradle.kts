plugins {
    java
    id("org.springframework.boot") version "3.4.0"
    id("io.spring.dependency-management") version "1.1.6"
    id("io.github.jpersist.hibernate-persistence") version "1.10.0"
}

group = "com.example"
version = "0.1.0"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Align JPersist's JPA configuration with Spring Boot's managed Hibernate version
    jpa(platform("org.springframework.boot:spring-boot-dependencies:3.4.0"))

    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("com.h2database:h2")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Showcase JPersist 1.9.1: Offline Query Linting with custom dialect/compliance settings
persistence {
    main {
        // Optional: Explicitly customize the generated META-INF/persistence.xml
        persistenceUnits {
            create("orders-pu") {
                transactionType.set("RESOURCE_LOCAL")
                properties.putAll(
                    mapOf(
                        "hibernate.hbm2ddl.auto" to "create-drop",
                        "hibernate.format_sql" to "true",
                        "hibernate.jdbc.batch_size" to "25"
                    )
                )
            }
        }

        linter {
            settings.put("hibernate.jpa.compliance.query", "true")
        }
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    classpath = files(layout.buildDirectory.dir("enhanced/classes/java/main")) + classpath
}
