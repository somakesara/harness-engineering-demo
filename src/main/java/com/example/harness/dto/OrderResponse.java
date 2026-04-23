package com.example.harness.dto;

import com.example.harness.domain.Order;
import com.example.harness.domain.OrderStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        UUID userId,
        OrderStatus status,
        long totalCents,
        List<OrderItemResponse> items,
        Instant createdAt
) {
    public record OrderItemResponse(
            UUID productId,
            String productName,
            int quantity,
            long unitPriceCents,
            long lineTotalCents
    ) {}

    public static OrderResponse from(Order order) {
        List<OrderItemResponse> itemResponses = order.getItems().stream()
                .map(item -> new OrderItemResponse(
                        item.getProduct().getId(),
                        item.getProduct().getName(),
                        item.getQuantity(),
                        item.getUnitPriceCents(),
                        item.getUnitPriceCents() * item.getQuantity()
                ))
                .toList();

        return new OrderResponse(
                order.getId(),
                order.getUser().getId(),
                order.getStatus(),
                order.getTotalCents(),
                itemResponses,
                order.getCreatedAt()
        );
    }
}
