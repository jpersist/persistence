package com.example.quarkus;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import io.quarkus.test.junit.QuarkusIntegrationTest;
import org.junit.jupiter.api.Test;

@QuarkusIntegrationTest
class ProductPersistenceIntegrationTest {

    @Test
    void verifiesNativeExecutablePersistsAndQueriesProducts() {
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
