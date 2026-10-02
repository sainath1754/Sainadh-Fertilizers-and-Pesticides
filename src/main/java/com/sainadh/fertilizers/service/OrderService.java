package com.sainadh.fertilizers.service;

import com.sainadh.fertilizers.model.*;
import com.sainadh.fertilizers.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;

    // Place order with full customer delivery & payment details
    @Transactional
    public OrderRecord placeOrderWithDetails(Long userId, String customerName, String email,
                                             String phone, String deliveryAddress, String city,
                                             String state, String pincode, String paymentMethod) {
        User user = userRepository.findById(userId).orElseThrow();
        List<CartItem> cartItems = cartItemRepository.findByUserId(userId);

        if (cartItems.isEmpty()) {
            return null; // Nothing to order
        }

        // Calculate total
        double total = 0;
        for (CartItem ci : cartItems) {
            total += ci.getProduct().getPrice() * ci.getQuantity();
        }

        // Create order with delivery info
        OrderRecord order = OrderRecord.builder()
                .user(user)
                .customerName(customerName != null && !customerName.isBlank() ? customerName : user.getFullName())
                .email(email != null && !email.isBlank() ? email : user.getEmail())
                .phone(phone)
                .deliveryAddress(deliveryAddress)
                .city(city)
                .state(state)
                .pincode(pincode)
                .paymentMethod(paymentMethod != null && !paymentMethod.isBlank() ? paymentMethod : "Cash on Delivery")
                .totalAmount(total)
                .status("PLACED")
                .build();

        // Add order items
        for (CartItem ci : cartItems) {
            OrderItem orderItem = OrderItem.builder()
                    .order(order)
                    .product(ci.getProduct())
                    .quantity(ci.getQuantity())
                    .price(ci.getProduct().getPrice())
                    .build();
            order.getItems().add(orderItem);
        }

        OrderRecord savedOrder = orderRepository.save(order);

        // Clear cart after placing order
        cartItemRepository.deleteByUserId(userId);

        log.info("Order #{} placed by user {} — total: ₹{}", savedOrder.getId(), userId, total);

        // Send email receipt
        emailService.sendOrderReceipt(savedOrder, order.getEmail());

        return savedOrder;
    }

    // Overload for backward compatibility
    @Transactional
    public OrderRecord placeOrder(Long userId) {
        User user = userRepository.findById(userId).orElseThrow();
        return placeOrderWithDetails(userId, user.getFullName(), user.getEmail(),
                "N/A", "Standard Delivery", "Local", "State", "000000", "Cash on Delivery");
    }

    // Get all orders for a user (most recent first)
    public List<OrderRecord> getOrdersByUser(Long userId) {
        return orderRepository.findByUserIdOrderByOrderedAtDesc(userId);
    }

    // Get ALL orders across all users (for Admin)
    public List<OrderRecord> getAllOrders() {
        return orderRepository.findAllByOrderByOrderedAtDesc();
    }

    // Update order status (Admin function)
    @Transactional
    public boolean updateOrderStatus(Long orderId, String newStatus) {
        return orderRepository.findById(orderId).map(order -> {
            order.setStatus(newStatus.toUpperCase().trim());
            orderRepository.save(order);
            log.info("Order #{} status updated to {}", orderId, newStatus);
            return true;
        }).orElse(false);
    }

    // Count orders for a user
    public long countOrdersByUser(Long userId) {
        return orderRepository.countByUserId(userId);
    }

    // Total orders count across system
    public long countAllOrders() {
        return orderRepository.count();
    }

    // Count orders by status
    public long countOrdersByStatus(String status) {
        return orderRepository.countByStatus(status);
    }
}
