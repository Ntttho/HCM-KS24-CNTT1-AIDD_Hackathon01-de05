package com.cateringbox.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "order_quantity_histories")
public class OrderQuantityHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "order_id", nullable = false)
  @JsonIgnore
  private MealOrder order;

  @Column(name = "order_id", insertable = false, updatable = false)
  private Long orderId;

  @Column(name = "old_quantity", nullable = false)
  private int oldQuantity;

  @Column(name = "new_quantity", nullable = false)
  private int newQuantity;

  @Column(name = "added_quantity", nullable = false)
  private int addedQuantity;

  @Column(nullable = false)
  private int fee;

  @Column(name = "modified_date", nullable = false)
  private LocalDate modifiedDate;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public MealOrder getOrder() { return order; }
  public void setOrder(MealOrder order) {
    this.order = order;
    this.orderId = order != null ? order.getId() : null;
  }

  public Long getOrderId() {
    return orderId != null ? orderId : (order != null ? order.getId() : null);
  }
  public void setOrderId(Long orderId) { this.orderId = orderId; }

  public int getOldQuantity() { return oldQuantity; }
  public void setOldQuantity(int oldQuantity) { this.oldQuantity = oldQuantity; }

  public int getNewQuantity() { return newQuantity; }
  public void setNewQuantity(int newQuantity) { this.newQuantity = newQuantity; }

  public int getAddedQuantity() { return addedQuantity; }
  public void setAddedQuantity(int addedQuantity) { this.addedQuantity = addedQuantity; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getModifiedDate() { return modifiedDate; }
  public void setModifiedDate(LocalDate modifiedDate) { this.modifiedDate = modifiedDate; }
}
