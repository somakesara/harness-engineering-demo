package com.example.harness.service;

import com.example.harness.domain.Order;
import com.example.harness.domain.OrderItem;
import com.example.harness.domain.OrderStatus;
import com.example.harness.domain.Product;
import com.example.harness.dto.CreateOrderRequest;
import com.example.harness.dto.OrderResponse;
import com.example.harness.exception.InsufficientStockException;
import com.example.harness.exception.ResourceNotFoundException;
import com.example.harness.repository.OrderRepository;
import com.example.harness.repository.ProductRepository;
import com.example.harness.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    // Constructor injection — field @Autowired blocked by pre-commit guardrail
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request) {
        var user = userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: " + request.userId()));

        var order = new Order();
        order.setUser(user);

        for (var itemRequest : request.items()) {
            Product product = productRepository.findById(itemRequest.productId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product not found: " + itemRequest.productId()));

            int updated = productRepository.decrementStock(product.getId(), itemRequest.quantity());
            if (updated == 0) {
                throw new InsufficientStockException(product.getSku(), itemRequest.quantity(), product.getStock());
            }

            var item = new OrderItem();
            item.setProduct(product);
            item.setQuantity(itemRequest.quantity());
            item.setUnitPriceCents(product.getPriceCents());
            order.addItem(item);
        }

        // Note: we log orderId only — never user email or PII (enforced by pre-commit guardrail)
        log.info("Order created: orderId={}, itemCount={}", order.getId(), order.getItems().size());

        Order saved = orderRepository.save(order);
        return OrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID orderId) {
        return orderRepository.findByIdWithItems(orderId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrdersForUser(UUID userId) {
        return orderRepository.findAllByUserIdWithItems(userId).stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional
    public OrderResponse cancelOrder(UUID orderId) {
        Order order = orderRepository.findByIdWithItems(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));

        if (order.getStatus() == OrderStatus.SHIPPED) {
            throw new IllegalStateException("Cannot cancel an order that has already shipped.");
        }

        order.setStatus(OrderStatus.CANCELLED);
        log.info("Order cancelled: orderId={}", orderId);
        return OrderResponse.from(orderRepository.save(order));
    }
}
