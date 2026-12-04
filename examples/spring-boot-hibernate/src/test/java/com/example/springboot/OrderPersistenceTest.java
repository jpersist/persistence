package com.example.springboot;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.springboot.domain.OrderEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceUtil;
import jakarta.persistence.Persistence;
import org.hibernate.engine.spi.PersistentAttributeInterceptable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class OrderPersistenceTest {

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void verifiesBytecodeEnhancementAndLazyAttributeLoading() {
        // 1. Persist an entity with a heavy @Lob payload
        var order = new OrderEntity("alice@example.com", "{\"event\":\"CREATED\",\"items\":42}");
        entityManager.persist(order);
        entityManager.flush();
        entityManager.clear();

        // 2. Fetch via the compile-time linted @NamedQuery
        var loaded = entityManager.createNamedQuery("Order.findByCustomerEmail", OrderEntity.class)
                .setParameter("email", "alice@example.com")
                .getSingleResult();

        // 3. Prove JPersist bytecode enhancement instrumented the class
        assertThat(loaded).isInstanceOf(PersistentAttributeInterceptable.class);

        // 4. Prove @Basic(fetch = FetchType.LAZY) actually deferred loading the LOB column
        PersistenceUtil persistenceUtil = Persistence.getPersistenceUtil();
        assertThat(persistenceUtil.isLoaded(loaded, "customerEmail")).isTrue();
        assertThat(persistenceUtil.isLoaded(loaded, "auditPayload")).isFalse();

        // 5. Trigger on-demand lazy loading
        assertThat(loaded.getAuditPayload()).contains("CREATED");
        assertThat(persistenceUtil.isLoaded(loaded, "auditPayload")).isTrue();
    }

}
