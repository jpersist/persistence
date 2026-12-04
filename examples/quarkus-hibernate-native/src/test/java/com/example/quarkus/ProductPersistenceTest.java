package com.example.quarkus;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

import com.example.quarkus.domain.ProductEntity;
import io.quarkus.test.junit.QuarkusTest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.hibernate.engine.spi.PersistentAttributeInterceptable;
import org.hibernate.engine.spi.SelfDirtinessTracker;
import org.junit.jupiter.api.Test;

@QuarkusTest
class ProductPersistenceTest {

    @Test
    void verifiesHibernateBytecodeEnhancementAndGraalVMMetadata() throws IOException {
        // 1. Prove JPersist's hibernateEnhanceClasses instrumented the entity at build time
        assertThat(PersistentAttributeInterceptable.class.isAssignableFrom(ProductEntity.class)).isTrue();
        assertThat(SelfDirtinessTracker.class.isAssignableFrom(ProductEntity.class)).isTrue();

        // 2. Prove generateJPAGraalVMMetadata emitted reflect-config.json for native-image builds
        Path reflectConfig = Path.of(
                "build/generated/graalvm-resources/main/META-INF/native-image/com/example/quarkus-hibernate-native/reflect-config.json"
        );
        assertThat(reflectConfig).exists();
        assertThat(Files.readString(reflectConfig)).contains("com.example.quarkus.domain.ProductEntity");

        // 3. Persist & query end-to-end through Quarkus REST + Hibernate
        given()
            .contentType("application/json")
            .body("""
                {
                  "sku": "SKU-9001",
                  "name": "Mechanical Keyboard",
                  "price": 149.99,
                  "technicalSpecs": "Hot-swappable tactile switches, aluminum chassis"
                }
                """)
        .when()
            .post("/products")
        .then()
            .statusCode(201)
            .body("sku", equalTo("SKU-9001"));

        given()
        .when()
            .get("/products/SKU-9001")
        .then()
            .statusCode(200)
            .body("name", equalTo("Mechanical Keyboard"));
    }

}
