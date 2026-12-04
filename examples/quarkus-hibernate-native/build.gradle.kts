plugins {
    java
    id("io.quarkus") version "3.27.0"
    id("io.github.jpersist.jpa") version "1.10.0"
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

val quarkusPlatformGroupId = project.property("quarkusPlatformGroupId").toString()
val quarkusPlatformArtifactId = project.property("quarkusPlatformArtifactId").toString()
val quarkusPlatformVersion = project.property("quarkusPlatformVersion").toString()

dependencies {
    implementation(enforcedPlatform("${quarkusPlatformGroupId}:${quarkusPlatformArtifactId}:${quarkusPlatformVersion}"))
    jpa(enforcedPlatform("${quarkusPlatformGroupId}:${quarkusPlatformArtifactId}:${quarkusPlatformVersion}"))

    implementation("io.quarkus:quarkus-arc")
    implementation("io.quarkus:quarkus-rest-jackson")
    implementation("io.quarkus:quarkus-agroal")
    implementation("io.quarkus:quarkus-jdbc-h2")
    implementation("io.quarkus:quarkus-container-image-docker")
    implementation("io.quarkus:quarkus-hibernate-orm")

    jpa("org.hibernate.orm:hibernate-core")

    testImplementation("io.quarkus:quarkus-junit5")
    testImplementation("io.rest-assured:rest-assured")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

persistence {
    main {
        // Showcase offline schema validation & query linting (Hibernate-specific SPIs!)
        validation {
            settings.put("hibernate.default_schema", "inventory")
        }

        linter {
            settings.put("hibernate.jpa.compliance.query", "true")
        }
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}

tasks.matching { it.name == "quarkusBuild" || it.name == "quarkusAppPartsBuild" }.configureEach {
    dependsOn(tasks.named("classes"))
}
