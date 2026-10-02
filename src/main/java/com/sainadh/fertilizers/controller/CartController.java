package com.sainadh.fertilizers.controller;

import com.sainadh.fertilizers.model.OrderRecord;
import com.sainadh.fertilizers.model.User;
import com.sainadh.fertilizers.repository.UserRepository;
import com.sainadh.fertilizers.service.CartService;
import com.sainadh.fertilizers.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Slf4j
@Controller
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final OrderService orderService;
    private final UserRepository userRepository;

    // Show cart page with user details pre-populated
    @GetMapping("/cart")
    public String cartPage(
            @AuthenticationPrincipal UserDetails userDetails,
            Model model) {

        userRepository.findByUsername(userDetails.getUsername()).ifPresent(user -> {
            model.addAttribute("currentUser", user);
            model.addAttribute("cartItems", cartService.getCartItems(user.getId()));
            model.addAttribute("cartTotal", cartService.getCartTotal(user.getId()));
            model.addAttribute("cartCount", cartService.getCartCount(user.getId()));
        });

        return "cart";
    }

    // Update quantity of a cart item
    @PostMapping("/cart/update")
    public String updateQuantity(
            @RequestParam Long cartItemId,
            @RequestParam int quantity,
            RedirectAttributes redirectAttributes) {

        cartService.updateQuantity(cartItemId, quantity);
        redirectAttributes.addFlashAttribute("successMsg", "Cart updated.");
        return "redirect:/cart";
    }

    // Remove item from cart
    @PostMapping("/cart/remove")
    public String removeItem(
            @RequestParam Long cartItemId,
            RedirectAttributes redirectAttributes) {

        cartService.removeFromCart(cartItemId);
        redirectAttributes.addFlashAttribute("successMsg", "Item removed from cart.");
        return "redirect:/cart";
    }

    // Checkout — place order with full shipping & payment details, send email receipt
    @PostMapping("/cart/checkout")
    public String checkout(
            @RequestParam(required = false) String customerName,
            @RequestParam(required = false) String email,
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String deliveryAddress,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String pincode,
            @RequestParam(required = false, defaultValue = "Cash on Delivery") String paymentMethod,
            @AuthenticationPrincipal UserDetails userDetails,
            RedirectAttributes redirectAttributes) {

        User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
        if (user == null) {
            return "redirect:/login";
        }

        // Validate essential address info
        if (deliveryAddress == null || deliveryAddress.trim().length() < 5) {
            redirectAttributes.addFlashAttribute("errorMsg", "Please provide a valid delivery street address.");
            return "redirect:/cart";
        }

        String recipientEmail = (email != null && !email.isBlank()) ? email.trim() : user.getEmail();
        String recipientName = (customerName != null && !customerName.isBlank()) ? customerName.trim() : user.getFullName();

        OrderRecord order = orderService.placeOrderWithDetails(
                user.getId(),
                recipientName,
                recipientEmail,
                phone,
                deliveryAddress.trim(),
                city != null ? city.trim() : "",
                state != null ? state.trim() : "",
                pincode != null ? pincode.trim() : "",
                paymentMethod
        );

        if (order != null) {
            redirectAttributes.addFlashAttribute("successMsg",
                    "🎉 Order #" + order.getId() + " placed successfully! A detailed receipt has been sent to " +
                            recipientEmail + ". Total: ₹" + String.format("%.2f", order.getTotalAmount()));
            // Redirect straight to user's order history page
            return "redirect:/orders";
        } else {
            redirectAttributes.addFlashAttribute("errorMsg", "Your cart is empty. Please add items before checking out.");
            return "redirect:/cart";
        }
    }
}
