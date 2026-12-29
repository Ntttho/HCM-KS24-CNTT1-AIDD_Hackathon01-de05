package com.cateringbox.dto;

public class DailyReportResponse {
  private String date;
  private int deliveredOrders;
  private int deliveredQuantity;
  private int totalDailyLimit;
  private int occupancyRate;
  private int revenue;

  public DailyReportResponse() {}

  public DailyReportResponse(
      String date,
      int deliveredOrders,
      int deliveredQuantity,
      int totalDailyLimit,
      int occupancyRate,
      int revenue) {
    this.date = date;
    this.deliveredOrders = deliveredOrders;
    this.deliveredQuantity = deliveredQuantity;
    this.totalDailyLimit = totalDailyLimit;
    this.occupancyRate = occupancyRate;
    this.revenue = revenue;
  }

  public String getDate() { return date; }
  public void setDate(String date) { this.date = date; }

  public int getDeliveredOrders() { return deliveredOrders; }
  public void setDeliveredOrders(int deliveredOrders) { this.deliveredOrders = deliveredOrders; }

  public int getDeliveredQuantity() { return deliveredQuantity; }
  public void setDeliveredQuantity(int deliveredQuantity) { this.deliveredQuantity = deliveredQuantity; }

  public int getTotalDailyLimit() { return totalDailyLimit; }
  public void setTotalDailyLimit(int totalDailyLimit) { this.totalDailyLimit = totalDailyLimit; }

  public int getOccupancyRate() { return occupancyRate; }
  public void setOccupancyRate(int occupancyRate) { this.occupancyRate = occupancyRate; }

  public int getRevenue() { return revenue; }
  public void setRevenue(int revenue) { this.revenue = revenue; }
}
