package com.example.quarkus.config;

import io.quarkus.arc.Unremovable;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.RequestScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Persistence;

import java.util.Map;
import javax.sql.DataSource;

@Startup
@Unremovable
@ApplicationScoped
public class JpaProducer {

    private final EntityManagerFactory emf;

    @Inject
    public JpaProducer(DataSource dataSource) {
        Map<String, Object> props = Map.of(
                "jakarta.persistence.nonJtaDataSource", dataSource
        );
        this.emf = Persistence.createEntityManagerFactory("inventory-pu", props);
    }

    @Produces
    @RequestScoped
    public EntityManager createEntityManager() {
        return emf.createEntityManager();
    }

    public void closeEntityManager(@Disposes EntityManager em) {
        if (em.isOpen()) {
            em.close();
        }
    }

    void onShutdown(@Observes ShutdownEvent ev) {
        if (emf.isOpen()) {
            emf.close();
        }
    }

}
