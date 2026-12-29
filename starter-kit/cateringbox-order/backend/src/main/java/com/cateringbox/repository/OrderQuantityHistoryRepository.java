package com.cateringbox.repository;

import com.cateringbox.model.OrderQuantityHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderQuantityHistoryRepository extends JpaRepository<OrderQuantityHistory, Long> {
  List<OrderQuantityHistory> findByOrderIdOrderByIdAsc(Long orderId);
}
