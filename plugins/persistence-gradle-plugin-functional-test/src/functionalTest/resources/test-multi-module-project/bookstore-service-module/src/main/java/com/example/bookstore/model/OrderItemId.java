package com.example.bookstore.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

public class OrderItemId implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private Integer id;

    private UUID order;

    public OrderItemId() {
    }

    public OrderItemId(Integer id, UUID order) {
        this.id = id;
        this.order = order;
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public UUID getOrder() {
        return order;
    }

    public void setOrder(UUID order) {
        this.order = order;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, order);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        OrderItemId that = (OrderItemId) o;
        return Objects.equals(id, that.id) && Objects.equals(order, that.order);
    }

}
