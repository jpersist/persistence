package com.example.quarkus.web;

import com.example.quarkus.domain.ProductEntity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.math.BigDecimal;

@Path("/products")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ProductResource {

    @Inject
    EntityManager entityManager;

    public record CreateProductRequest(String sku, String name, BigDecimal price, String technicalSpecs) {}

    public record ProductResponse(Long id, String sku, String name, BigDecimal price) {}

    @POST
    @Transactional
    public Response create(CreateProductRequest request) {
        var entity = new ProductEntity(
                request.sku(),
                request.name(),
                request.price(),
                request.technicalSpecs()
        );
        entityManager.persist(entity);
        return Response.status(Response.Status.CREATED)
                .entity(new ProductResponse(entity.getId(), entity.getSku(), entity.getName(), entity.getPrice()))
                .build();
    }

    @GET
    @Path("/{sku}")
    public ProductResponse findBySku(@PathParam("sku") String sku) {
        var entity = entityManager.createNamedQuery("Product.findBySku", ProductEntity.class)
                .setParameter("sku", sku)
                .getSingleResult();
        return new ProductResponse(entity.getId(), entity.getSku(), entity.getName(), entity.getPrice());
    }

}
