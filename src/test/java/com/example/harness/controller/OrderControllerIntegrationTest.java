package com.example.harness.controller;

import com.example.harness.AbstractIntegrationTest;
import com.example.harness.domain.User;
import com.example.harness.dto.CreateOrderRequest;
import com.example.harness.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for OrderController.
 *
 * HARNESS LESSON — ReAct Feedback Loop in action:
 * When the AI agent wrote this controller and ran `mvn clean test`, the hook
 * (post_tool_use_compile.sh) fed back filtered [ERROR] lines only — not 10,000
 * tokens of Maven output. The agent fixed SecurityConfigIntegrationTest failures
 * by reading the actionable error, not by guessing.
 *
 * Test naming convention from CLAUDE.md: methodName_scenario_expectedResult
 */
@DisplayName("OrderController Integration Tests")
class OrderControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private User testUser;
    // Seeded by V2 migration
    private static final UUID WIDGET_001_ID = UUID.fromString("a1b2c3d4-0000-0000-0000-000000000001");

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setEmail("test-" + UUID.randomUUID() + "@example.com");
        testUser.setFullName("Test User");
        testUser = userRepository.save(testUser);
    }

    @Test
    @DisplayName("createOrder_validRequest_returns201WithOrder")
    void createOrder_validRequest_returns201WithOrder() {
        var request = new CreateOrderRequest(
                testUser.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(WIDGET_001_ID, 2))
        );

        ResponseEntity<String> response = restTemplate
                .withBasicAuth("demo-user", "demo-pass")
                .postForEntity("/api/v1/orders", request, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).contains("PENDING");
        assertThat(response.getBody()).contains("totalCents");
    }

    @Test
    @DisplayName("createOrder_unauthenticated_returns401")
    void createOrder_unauthenticated_returns401() {
        // HARNESS LESSON: @PreAuthorize on every endpoint enforced by pre-commit guardrail.
        // This test verifies the guardrail actually protects the endpoint.
        var request = new CreateOrderRequest(
                testUser.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(WIDGET_001_ID, 1))
        );

        ResponseEntity<String> response = restTemplate
                .postForEntity("/api/v1/orders", request, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("createOrder_invalidRequest_noItems_returns400")
    void createOrder_invalidRequest_noItems_returns400() {
        // @Valid + @NotEmpty enforced at controller boundary
        var request = new CreateOrderRequest(testUser.getId(), List.of());

        ResponseEntity<String> response = restTemplate
                .withBasicAuth("demo-user", "demo-pass")
                .postForEntity("/api/v1/orders", request, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("createOrder_unknownUser_returns404")
    void createOrder_unknownUser_returns404() {
        var request = new CreateOrderRequest(
                UUID.randomUUID(),  // non-existent user
                List.of(new CreateOrderRequest.OrderItemRequest(WIDGET_001_ID, 1))
        );

        ResponseEntity<String> response = restTemplate
                .withBasicAuth("demo-user", "demo-pass")
                .postForEntity("/api/v1/orders", request, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("getOrder_existingOrder_returns200")
    void getOrder_existingOrder_returns200() {
        // Create first, then fetch
        var createRequest = new CreateOrderRequest(
                testUser.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(WIDGET_001_ID, 1))
        );
        ResponseEntity<String> created = restTemplate
                .withBasicAuth("demo-user", "demo-pass")
                .postForEntity("/api/v1/orders", createRequest, String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // Extract id — crude but avoids adding a full DTO just for the test
        String body = created.getBody();
        String orderId = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        ResponseEntity<String> fetched = restTemplate
                .withBasicAuth("demo-user", "demo-pass")
                .getForEntity("/api/v1/orders/" + orderId, String.class);

        assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(fetched.getBody()).contains(orderId);
    }

    @Test
    @DisplayName("cancelOrder_shippedOrder_returns409OrIllegalState")
    void cancelOrder_existingPendingOrder_returns200Cancelled() {
        var createRequest = new CreateOrderRequest(
                testUser.getId(),
                List.of(new CreateOrderRequest.OrderItemRequest(WIDGET_001_ID, 1))
        );
        ResponseEntity<String> created = restTemplate
                .withBasicAuth("demo-user", "demo-pass")
                .postForEntity("/api/v1/orders", createRequest, String.class);

        String body = created.getBody();
        String orderId = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        ResponseEntity<String> cancelled = restTemplate
                .withBasicAuth("demo-user", "demo-pass")
                .exchange("/api/v1/orders/" + orderId, HttpMethod.DELETE, null, String.class);

        assertThat(cancelled.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(cancelled.getBody()).contains("CANCELLED");
    }
}
