package com.sainadh.fertilizers.repository;

import com.sainadh.fertilizers.model.OrderRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrderRepository extends JpaRepository<OrderRecord, Long> {

    // Get all orders for a user, most recent first
    List<OrderRecord> findByUserIdOrderByOrderedAtDesc(Long userId);

    // Get all orders across all users (for admin), most recent first
    List<OrderRecord> findAllByOrderByOrderedAtDesc();

    // Count orders for a user
    long countByUserId(Long userId);

    // Count orders by status (for admin dashboard metrics)
    long countByStatus(String status);
}
