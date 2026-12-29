package com.cateringbox.controller;

import com.cateringbox.dto.CreateOrderRequest;
import com.cateringbox.dto.DeliverOrderRequest;
import com.cateringbox.dto.IncreaseQuantityRequest;
import com.cateringbox.dto.IncreaseQuantityResponse;
import com.cateringbox.model.MealOrder;
import com.cateringbox.service.MealOrderService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class MealOrderController {
  private final MealOrderService mealOrderService;

  public MealOrderController(MealOrderService mealOrderService) {
    this.mealOrderService = mealOrderService;
  }

  @GetMapping
  public Map<String, List<MealOrder>> listOrders(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String date) {
    return Map.of("orders", mealOrderService.listOrders(status, date));
  }

  @PostMapping
  public ResponseEntity<Map<String, MealOrder>> createOrder(@RequestBody CreateOrderRequest request) {
    MealOrder created = mealOrderService.createOrder(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("order", created));
  }

  @PostMapping("/{id}/confirm")
  public Map<String, MealOrder> confirmOrder(@PathVariable Long id) {
    return Map.of("order", mealOrderService.confirmOrder(id));
  }

  @PostMapping("/{id}/increase-quantity")
  public IncreaseQuantityResponse increaseQuantity(
      @PathVariable Long id,
      @RequestBody(required = false) IncreaseQuantityRequest request) {
    return mealOrderService.increaseOrderQuantity(id, request);
  }

  @GetMapping("/{id}/history")
  public Map<String, Object> getOrderHistory(@PathVariable Long id) {
    return Map.of("orderId", id, "history", mealOrderService.getOrderHistory(id));
  }

  @PostMapping("/{id}/deliver")
  public Map<String, MealOrder> deliverOrder(
      @PathVariable Long id,
      @RequestBody(required = false) DeliverOrderRequest request) {
    return Map.of("order", mealOrderService.deliverOrder(id, request));
  }
}
