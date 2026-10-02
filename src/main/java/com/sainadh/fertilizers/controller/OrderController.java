package com.sainadh.fertilizers.controller;

import com.sainadh.fertilizers.model.OrderRecord;
import com.sainadh.fertilizers.model.User;
import com.sainadh.fertilizers.repository.UserRepository;
import com.sainadh.fertilizers.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Slf4j
@Controller
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final UserRepository userRepository;

    // View orders: Admin sees ALL orders, Regular User sees ONLY their own orders
    @GetMapping("/orders")
    public String viewOrders(
            @AuthenticationPrincipal UserDetails userDetails,
            Model model) {

        if (userDetails == null) {
            return "redirect:/login";
        }

        User currentUser = userRepository.findByUsername(userDetails.getUsername())
                .orElse(null);

        if (currentUser == null) {
            return "redirect:/login";
        }

        boolean isAdmin = isAdminUser(currentUser);
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("currentUser", currentUser);

        if (isAdmin) {
            // Admin sees all customer orders across the platform
            List<OrderRecord> allOrders = orderService.getAllOrders();
            model.addAttribute("orders", allOrders);
            model.addAttribute("totalOrders", orderService.countAllOrders());
            model.addAttribute("placedCount", orderService.countOrdersByStatus("PLACED"));
            model.addAttribute("processingCount", orderService.countOrdersByStatus("PROCESSING"));
            model.addAttribute("shippedCount", orderService.countOrdersByStatus("SHIPPED"));
            model.addAttribute("deliveredCount", orderService.countOrdersByStatus("DELIVERED"));

            double totalRevenue = allOrders.stream()
                    .filter(o -> !"CANCELLED".equalsIgnoreCase(o.getStatus()))
                    .mapToDouble(OrderRecord::getTotalAmount)
                    .sum();
            model.addAttribute("totalRevenue", totalRevenue);

            log.info("Admin {} accessed order management — {} total orders", currentUser.getUsername(), allOrders.size());
        } else {
            // Regular user sees only their own orders
            List<OrderRecord> userOrders = orderService.getOrdersByUser(currentUser.getId());
            model.addAttribute("orders", userOrders);
            log.info("User {} accessed their orders — {} orders", currentUser.getUsername(), userOrders.size());
        }

        return "orders";
    }

    // Admin updates status of any order (PLACED, PROCESSING, SHIPPED, DELIVERED, CANCELLED)
    @PostMapping("/orders/{id}/status")
    public String updateOrderStatus(
            @PathVariable Long id,
            @RequestParam String status,
            @AuthenticationPrincipal UserDetails userDetails,
            RedirectAttributes redirectAttributes) {

        User currentUser = userRepository.findByUsername(userDetails.getUsername())
                .orElse(null);

        if (currentUser == null || !isAdminUser(currentUser)) {
            redirectAttributes.addFlashAttribute("errorMsg", "Access Denied: Only administrators can update order status.");
            return "redirect:/orders";
        }

        boolean updated = orderService.updateOrderStatus(id, status);
        if (updated) {
            redirectAttributes.addFlashAttribute("successMsg",
                    "Order #" + id + " status successfully updated to " + status.toUpperCase() + ".");
        } else {
            redirectAttributes.addFlashAttribute("errorMsg", "Order #" + id + " not found.");
        }

        return "redirect:/orders";
    }

    // Helper method to verify administrator credentials
    private boolean isAdminUser(User user) {
        if (user == null) return false;
        return "ADMIN".equalsIgnoreCase(user.getRole())
                || "sainadh1754@gmail.com".equalsIgnoreCase(user.getEmail())
                || "admin".equalsIgnoreCase(user.getUsername());
    }
}
