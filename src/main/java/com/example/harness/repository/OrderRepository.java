package com.example.harness.repository;

import com.example.harness.domain.Order;
import com.example.harness.domain.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    // Named JPQL parameters — never string concatenation (enforced by pre-commit guardrail)
    List<Order> findByUserIdAndStatus(UUID userId, OrderStatus status);

    // Eager-fetch items to avoid N+1 on the response mapping
    @Query("SELECT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.product WHERE o.id = :id")
    Optional<Order> findByIdWithItems(@Param("id") UUID id);

    @Query("SELECT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.product WHERE o.user.id = :userId")
    List<Order> findAllByUserIdWithItems(@Param("userId") UUID userId);
}
