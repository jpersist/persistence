plugins {
    java
    id("io.quarkus") version "3.27.0"
    id("io.github.jpersist.eclipse-persistence") version "1.11.0"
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
    jpa(platform("org.eclipse.persistence:org.eclipse.persistence.parent:4.0.9"))
    implementation(enforcedPlatform("${quarkusPlatformGroupId}:${quarkusPlatformArtifactId}:${quarkusPlatformVersion}"))

    implementation("io.quarkus:quarkus-arc")
    implementation("io.quarkus:quarkus-rest-jackson")
    implementation("io.quarkus:quarkus-agroal")
    implementation("io.quarkus:quarkus-jdbc-h2")
    implementation("io.quarkus:quarkus-container-image-docker")
    implementation("org.eclipse.persistence:org.eclipse.persistence.jpa:4.0.9")
    implementation("org.ow2.asm:asm:9.7.1")

    runtimeOnly("jakarta.jms:jakarta.jms-api:3.1.0")
    runtimeOnly("jakarta.mail:jakarta.mail-api:2.1.3")

    testImplementation("io.quarkus:quarkus-junit5")
    testImplementation("io.rest-assured:rest-assured")
    testImplementation("org.assertj:assertj-core:3.27.7")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

persistence {
    main {
        persistenceUnits {
            maybeCreate("inventory-pu").apply {
                transactionType.set("RESOURCE_LOCAL")
                provider.set("org.eclipse.persistence.jpa.PersistenceProvider")
                properties.putAll(
                    mapOf(
                        "eclipselink.ddl-generation" to "drop-and-create-tables",
                        "eclipselink.ddl-generation.output-mode" to "database",
                        "eclipselink.logging.level" to "FINE",
                        "eclipselink.weaving" to "static"
                    )
                )
            }
        }
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
}

tasks.matching { it.name == "quarkusBuild" || it.name == "quarkusAppPartsBuild" }.configureEach {
    dependsOn(tasks.named("classes"))
}
