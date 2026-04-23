package com.example.harness.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

// Immutable record — CLAUDE.md mandates records for DTOs
public record CreateOrderRequest(

        @NotNull(message = "userId is required")
        UUID userId,

        @NotEmpty(message = "At least one item is required")
        @Valid
        List<OrderItemRequest> items
) {
    public record OrderItemRequest(
            @NotNull UUID productId,
            @NotNull @jakarta.validation.constraints.Min(1) Integer quantity
    ) {}
}
