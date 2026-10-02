package com.sainadh.fertilizers.service;

import com.sainadh.fertilizers.model.OrderItem;
import com.sainadh.fertilizers.model.OrderRecord;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;

/**
 * EmailService — handles sending detailed order receipts to customers.
 *
 * Gracefully operates in simulation mode if JavaMailSender is unconfigured or
 * mail credentials are not provided in application.properties.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${spring.mail.username:orders@sainadhfertilizers.com}")
    private String fromEmail;

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMMM yyyy, hh:mm a");

    /**
     * Sends an itemized HTML receipt for the placed order.
     */
    public void sendOrderReceipt(OrderRecord order, String recipientEmail) {
        if (recipientEmail == null || recipientEmail.isBlank()) {
            recipientEmail = order.getUser() != null ? order.getUser().getEmail() : null;
        }
        if (recipientEmail == null || recipientEmail.isBlank()) {
            log.warn("[EmailService] No recipient email found for Order #{}", order.getId());
            return;
        }

        String subject = "🌿 Order Confirmation #" + order.getId() + " — Sainadh Fertilizers & Pesticides";
        String htmlContent = buildReceiptHtml(order);

        // If JavaMailSender is configured, send the real email
        if (mailSender != null) {
            try {
                MimeMessage message = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
                helper.setFrom(fromEmail);
                helper.setTo(recipientEmail);
                helper.setSubject(subject);
                helper.setText(htmlContent, true);

                mailSender.send(message);
                log.info("[EmailService] Successfully sent order receipt for Order #{} to {}",
                        order.getId(), recipientEmail);
                return;
            } catch (Exception ex) {
                log.warn("[EmailService] Could not send live email (SMTP not configured or offline): {}", ex.getMessage());
            }
        }

        // Graceful fallback / simulation logging
        log.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        log.info("📧 [SIMULATED EMAIL RECEIPT] Sent to: {}", recipientEmail);
        log.info("    Subject: {}", subject);
        log.info("    Order ID: #{} | Total: ₹{} | Status: {}", order.getId(), order.getTotalAmount(), order.getStatus());
        log.info("    Delivery to: {} ({}), {}, {}",
                order.getCustomerName(), order.getPhone(), order.getDeliveryAddress(), order.getCity());
        log.info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }

    private String buildReceiptHtml(OrderRecord order) {
        StringBuilder itemsHtml = new StringBuilder();
        if (order.getItems() != null) {
            for (OrderItem item : order.getItems()) {
                double subtotal = item.getPrice() * item.getQuantity();
                itemsHtml.append(String.format("""
                    <tr>
                        <td style="padding:10px; border-bottom:1px solid #e0e0e0;">%s</td>
                        <td style="padding:10px; border-bottom:1px solid #e0e0e0; text-align:center;">%d</td>
                        <td style="padding:10px; border-bottom:1px solid #e0e0e0; text-align:right;">₹%.2f</td>
                        <td style="padding:10px; border-bottom:1px solid #e0e0e0; text-align:right; font-weight:600;">₹%.2f</td>
                    </tr>
                    """,
                    item.getProduct() != null ? item.getProduct().getName() : "Product",
                    item.getQuantity(),
                    item.getPrice(),
                    subtotal
                ));
            }
        }

        String orderDate = order.getOrderedAt() != null ? order.getOrderedAt().format(DATE_FMT) : "Just now";
        String customerName = order.getCustomerName() != null ? order.getCustomerName() : (order.getUser() != null ? order.getUser().getFullName() : "Valued Customer");
        String address = order.getDeliveryAddress() != null ? order.getDeliveryAddress() : "Standard Address";
        String city = order.getCity() != null ? order.getCity() : "";
        String state = order.getState() != null ? order.getState() : "";
        String pincode = order.getPincode() != null ? order.getPincode() : "";
        String phone = order.getPhone() != null ? order.getPhone() : "Not provided";
        String payment = order.getPaymentMethod() != null ? order.getPaymentMethod() : "Cash on Delivery";

        return String.format("""
            <!DOCTYPE html>
            <html>
            <head><meta charset="utf-8"></head>
            <body style="font-family:'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; background-color:#f4f9f5; margin:0; padding:20px; color:#1a1a2e;">
                <div style="max-width:600px; margin:0 auto; background:#ffffff; border-radius:12px; overflow:hidden; box-shadow:0 4px 20px rgba(0,0,0,0.08); border:1px solid #d4f1e3;">
                    <!-- Header -->
                    <div style="background:linear-gradient(135deg, #0b3d2c, #14644a); color:#ffffff; padding:25px; text-align:center;">
                        <h1 style="margin:0; font-size:24px; font-weight:700;">🌿 Sainadh Fertilizers &amp; Pesticides</h1>
                        <p style="margin:8px 0 0 0; font-size:14px; color:#c8e6c9;">Thank you for your order!</p>
                    </div>

                    <!-- Content -->
                    <div style="padding:25px;">
                        <div style="display:flex; justify-content:space-between; margin-bottom:20px;">
                            <div>
                                <p style="margin:0; font-size:12px; color:#5a6872; text-transform:uppercase;">Order Number</p>
                                <p style="margin:2px 0 0 0; font-size:18px; font-weight:700; color:#0b3d2c;">#%d</p>
                            </div>
                            <div style="text-align:right;">
                                <p style="margin:0; font-size:12px; color:#5a6872; text-transform:uppercase;">Order Date</p>
                                <p style="margin:2px 0 0 0; font-size:14px; font-weight:500;">%s</p>
                            </div>
                        </div>

                        <!-- Customer Details -->
                        <div style="background:#eaf7f0; border-radius:8px; padding:15px; margin-bottom:20px; font-size:13px; line-height:1.5;">
                            <strong style="color:#0b3d2c; font-size:14px;">Shipping &amp; Delivery Details:</strong><br>
                            <strong>Recipient:</strong> %s<br>
                            <strong>Address:</strong> %s, %s, %s - %s<br>
                            <strong>Phone:</strong> %s<br>
                            <strong>Payment Method:</strong> %s
                        </div>

                        <!-- Items Table -->
                        <table style="width:100%%; border-collapse:collapse; font-size:14px; margin-bottom:20px;">
                            <thead>
                                <tr style="background:#f0f7e6; color:#0b3d2c;">
                                    <th style="padding:10px; text-align:left;">Item</th>
                                    <th style="padding:10px; text-align:center;">Qty</th>
                                    <th style="padding:10px; text-align:right;">Price</th>
                                    <th style="padding:10px; text-align:right;">Total</th>
                                </tr>
                            </thead>
                            <tbody>
                                %s
                            </tbody>
                            <tfoot>
                                <tr>
                                    <td colspan="3" style="padding:12px 10px; text-align:right; font-weight:700; font-size:16px; color:#0b3d2c;">Total Amount:</td>
                                    <td style="padding:12px 10px; text-align:right; font-weight:800; font-size:18px; color:#14644a;">₹%.2f</td>
                                </tr>
                            </tfoot>
                        </table>

                        <p style="font-size:13px; color:#5a6872; line-height:1.6; margin-top:20px;">
                            Your order is currently <strong>%s</strong>. Our agronomic logistics team will prepare and dispatch your fertilizers and pesticides safely.
                        </p>
                    </div>

                    <!-- Footer -->
                    <div style="background:#f9fbf9; border-top:1px solid #eef3ee; padding:15px; text-align:center; font-size:12px; color:#7a8a92;">
                        Sainadh Fertilizers &amp; Pesticides &bull; Dedicated to Suresh Swamy Naidu Pragada<br>
                        Questions? Reach out to support at <a href="mailto:sainadh1754@gmail.com" style="color:#14644a; text-decoration:none;">sainadh1754@gmail.com</a>
                    </div>
                </div>
            </body>
            </html>
            """,
            order.getId(),
            orderDate,
            customerName,
            address, city, state, pincode,
            phone,
            payment,
            itemsHtml.toString(),
            order.getTotalAmount(),
            order.getStatus()
        );
    }
}
