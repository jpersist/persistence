package com.example.springboot.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "orders")
@NamedQuery(
    name = "Order.findByCustomerEmail",
    query = "SELECT o FROM OrderEntity o WHERE o.customerEmail = :email"
)
public class OrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String customerEmail;

    // Without build-time bytecode enhancement, Hibernate ignores FetchType.LAZY on basic fields
    @Lob
    @Basic(fetch = FetchType.LAZY)
    private String auditPayload;

    protected OrderEntity() {
    }

    public OrderEntity(String customerEmail, String auditPayload) {
        this.customerEmail = customerEmail;
        this.auditPayload = auditPayload;
    }

    public Long getId() {
        return id;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public void setCustomerEmail(String customerEmail) {
        this.customerEmail = customerEmail;
    }

    public String getAuditPayload() {
        return auditPayload;
    }

    public void setAuditPayload(String auditPayload) {
        this.auditPayload = auditPayload;
    }

}
