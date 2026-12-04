package com.example.quarkus.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "products")
@NamedQuery(
    name = "Product.findBySku",
    query = "SELECT p FROM ProductEntity p WHERE p.sku = :sku"
)
public class ProductEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String sku;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    // Requires EclipseLink static weaving (eclipseWeaveClasses) for lazy basic attributes
    @Lob
    @Basic(fetch = FetchType.LAZY)
    private String technicalSpecs;

    public ProductEntity() {
    }

    public ProductEntity(String sku, String name, BigDecimal price, String technicalSpecs) {
        this.sku = sku;
        this.name = name;
        this.price = price;
        this.technicalSpecs = technicalSpecs;
    }

    public Long getId() {
        return id;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public String getTechnicalSpecs() {
        return technicalSpecs;
    }

    public void setTechnicalSpecs(String technicalSpecs) {
        this.technicalSpecs = technicalSpecs;
    }

}
