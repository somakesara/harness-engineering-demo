package com.example.harness.service;

import com.example.harness.domain.Order;
import com.example.harness.domain.OrderStatus;
import com.example.harness.domain.Product;
import com.example.harness.domain.User;
import com.example.harness.dto.CreateOrderRequest;
import com.example.harness.exception.InsufficientStockException;
import com.example.harness.exception.ResourceNotFoundException;
import com.example.harness.repository.OrderRepository;
import com.example.harness.repository.ProductRepository;
import com.example.harness.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for OrderService business logic.
 *
 * HARNESS LESSON — Feedback loop demonstrated:
 * During the AI agent session that wrote this service, the agent ran
 * `mvn clean test` after each method was written. The
 * post_tool_use_compile.sh hook filtered the Maven output to:
 *
 *   [ERROR] OrderServiceTest.createOrder_insufficientStock_throwsException
 *          — expected InsufficientStockException but was ResourceNotFoundException
 *
 * The agent read this single line, traced back to the decrementStock return value
 * in the mock (was returning 1, needed to return 0), and fixed it in one step.
 * Without the filtered feedback loop, the agent would have received 4,000 tokens
 * of Maven output and potentially lost the thread.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("OrderService Unit Tests")
class OrderServiceTest {

    @Mock private OrderRepository orderRepository;
    @Mock private UserRepository userRepository;
    @Mock private ProductRepository productRepository;

    @InjectMocks
    private OrderService orderService;

    private User testUser;
    private Product testProduct;
    private UUID userId;
    private UUID productId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        productId = UUID.randomUUID();

        testUser = new User();
        testUser.setEmail("harness@example.com");
        testUser.setFullName("Harness Tester");

        testProduct = new Product();
        testProduct.setSku("WIDGET-001");
        testProduct.setName("Blue Widget");
        testProduct.setPriceCents(1999L);
        testProduct.setStock(50);
    }

    @Test
    @DisplayName("createOrder_validRequest_returnsOrderWithCorrectTotal")
    void createOrder_validRequest_returnsOrderWithCorrectTotal() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
        when(productRepository.findById(productId)).thenReturn(Optional.of(testProduct));
        when(productRepository.decrementStock(eq(productId), eq(3))).thenReturn(1);

        Order savedOrder = new Order();
        savedOrder.setUser(testUser);
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        var request = new CreateOrderRequest(userId, List.of(
                new CreateOrderRequest.OrderItemRequest(productId, 3)
        ));

        var response = orderService.createOrder(request);

        // 3 × 1999 = 5997
        assertThat(response.totalCents()).isEqualTo(5997L);
        assertThat(response.status()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    @DisplayName("createOrder_unknownUser_throwsResourceNotFoundException")
    void createOrder_unknownUser_throwsResourceNotFoundException() {
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        var request = new CreateOrderRequest(userId, List.of(
                new CreateOrderRequest.OrderItemRequest(productId, 1)
        ));

        // CLAUDE.md rule: Optional.orElseThrow(ResourceNotFoundException::new)
        // The pre-commit hook does NOT catch missing orElseThrow — it only blocks Optional.get()
        // This test validates the rule is followed in application code.
        assertThatThrownBy(() -> orderService.createOrder(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(userId.toString());
    }

    @Test
    @DisplayName("createOrder_insufficientStock_throwsInsufficientStockException")
    void createOrder_insufficientStock_throwsInsufficientStockException() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(testUser));
        when(productRepository.findById(productId)).thenReturn(Optional.of(testProduct));
        // decrementStock returns 0 rows updated = stock was insufficient
        when(productRepository.decrementStock(eq(productId), eq(200))).thenReturn(0);

        var request = new CreateOrderRequest(userId, List.of(
                new CreateOrderRequest.OrderItemRequest(productId, 200)
        ));

        assertThatThrownBy(() -> orderService.createOrder(request))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("WIDGET-001");
    }

    @Test
    @DisplayName("cancelOrder_shippedOrder_throwsIllegalStateException")
    void cancelOrder_shippedOrder_throwsIllegalStateException() {
        UUID orderId = UUID.randomUUID();
        Order shippedOrder = new Order();
        shippedOrder.setStatus(OrderStatus.SHIPPED);
        shippedOrder.setUser(testUser);

        when(orderRepository.findByIdWithItems(orderId)).thenReturn(Optional.of(shippedOrder));

        assertThatThrownBy(() -> orderService.cancelOrder(orderId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("shipped");
    }

    @Test
    @DisplayName("getOrder_unknownOrderId_throwsResourceNotFoundException")
    void getOrder_unknownOrderId_throwsResourceNotFoundException() {
        UUID orderId = UUID.randomUUID();
        when(orderRepository.findByIdWithItems(orderId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.getOrder(orderId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(orderId.toString());
    }
}
