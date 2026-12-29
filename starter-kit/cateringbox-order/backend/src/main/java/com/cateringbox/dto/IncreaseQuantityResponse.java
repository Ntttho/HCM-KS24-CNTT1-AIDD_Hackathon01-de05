package com.cateringbox.dto;

import com.cateringbox.model.MealOrder;
import com.cateringbox.model.OrderQuantityHistory;
import java.util.List;

public class IncreaseQuantityResponse {
  private MealOrder order;
  private int fee;
  private List<OrderQuantityHistory> history;

  public IncreaseQuantityResponse() {}

  public IncreaseQuantityResponse(MealOrder order, int fee, List<OrderQuantityHistory> history) {
    this.order = order;
    this.fee = fee;
    this.history = history;
  }

  public MealOrder getOrder() { return order; }
  public void setOrder(MealOrder order) { this.order = order; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public List<OrderQuantityHistory> getHistory() { return history; }
  public void setHistory(List<OrderQuantityHistory> history) { this.history = history; }
}
