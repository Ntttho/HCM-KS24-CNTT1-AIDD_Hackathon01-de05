package com.cateringbox.service;

import com.cateringbox.dto.CreateOrderRequest;
import com.cateringbox.dto.DailyReportResponse;
import com.cateringbox.dto.DeliverOrderRequest;
import com.cateringbox.dto.IncreaseQuantityRequest;
import com.cateringbox.dto.IncreaseQuantityResponse;
import com.cateringbox.exception.ApiException;
import com.cateringbox.model.MealOrder;
import com.cateringbox.model.MenuItem;
import com.cateringbox.model.OrderQuantityHistory;
import com.cateringbox.model.OrderStatus;
import com.cateringbox.repository.MealOrderRepository;
import com.cateringbox.repository.MenuItemRepository;
import com.cateringbox.repository.OrderQuantityHistoryRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MealOrderService {
  public static final int MIN_ORDER_QUANTITY = 5;
  public static final int MAX_ADDED_QUANTITY_PER_MODIFICATION = 30;
  public static final int MAX_MODIFY_COUNT = 2;
  public static final int TIER1_LIMIT = 10;
  public static final int LATE_FEE_WAIVER_MINUTES = 30;
  public static final long MAX_SERVICE_FEE = 150_000L;

  private final MealOrderRepository mealOrderRepository;
  private final MenuItemRepository menuItemRepository;
  private final OrderQuantityHistoryRepository orderQuantityHistoryRepository;
  private final String configuredToday;

  public MealOrderService(
      MealOrderRepository mealOrderRepository,
      MenuItemRepository menuItemRepository,
      OrderQuantityHistoryRepository orderQuantityHistoryRepository,
      @Value("${cateringbox.today:2026-12-16}") String configuredToday) {
    this.mealOrderRepository = mealOrderRepository;
    this.menuItemRepository = menuItemRepository;
    this.orderQuantityHistoryRepository = orderQuantityHistoryRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public int calculateRemainingQuota(MenuItem menuItem, LocalDate deliveryDate) {
    int reserved = mealOrderRepository.sumReservedQuantity(
        menuItem.getId(), deliveryDate, OrderStatus.CANCELLED);
    return menuItem.getDailyLimit() - reserved;
  }

  public List<MenuItem> listMenuItems() {
    return menuItemRepository.findAllByOrderByIdAsc();
  }

  public List<MealOrder> listOrders(String statusFilter, String dateFilter) {
    OrderStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = OrderStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }

    LocalDate deliveryDate = null;
    if (dateFilter != null && !dateFilter.isEmpty()) {
      deliveryDate = parseStrictDate(dateFilter, "date");
    }

    List<MealOrder> orders = mealOrderRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final OrderStatus targetStatus = status;
      orders = orders.stream().filter(o -> o.getStatus() == targetStatus).toList();
    }
    if (deliveryDate != null) {
      final LocalDate targetDate = deliveryDate;
      orders = orders.stream().filter(o -> targetDate.equals(o.getDeliveryDate())).toList();
    }
    return orders;
  }

  @Transactional
  public MealOrder createOrder(CreateOrderRequest request) {
    if (request == null || request.getCompanyName() == null || request.getCompanyName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "companyName is required");
    }
    if (request.getMenuItemId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "menuItemId is required");
    }
    MenuItem menuItem = menuItemRepository.findById(request.getMenuItemId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Menu item not found"));
    LocalDate deliveryDate = parseStrictDate(request.getDeliveryDate(), "deliveryDate");
    if (!deliveryDate.isAfter(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "deliveryDate must be after today");
    }
    Integer quantity = request.getQuantity();
    if (quantity == null || quantity < MIN_ORDER_QUANTITY) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "quantity must be a whole number >= 5");
    }

    int remainingQuota = calculateRemainingQuota(menuItem, deliveryDate);
    if (quantity > remainingQuota) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Requested quantity exceeds remaining daily limit (" + remainingQuota + " remaining)");
    }

    MealOrder order = new MealOrder();
    order.setMenuItem(menuItem);
    order.setCompanyName(request.getCompanyName().trim());
    order.setDeliveryDate(deliveryDate);
    order.setQuantity(quantity);
    order.setUnitPrice(menuItem.getUnitPrice());
    order.setBaseAmount(quantity * menuItem.getUnitPrice());
    order.setStatus(OrderStatus.PENDING);
    return mealOrderRepository.save(order);
  }

  @Transactional
  public MealOrder confirmOrder(Long orderId) {
    MealOrder order = mealOrderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can be confirmed");
    }
    if (order.getDeliveryDate().isBefore(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot confirm an order whose deliveryDate has passed");
    }
    order.setStatus(OrderStatus.CONFIRMED);
    return mealOrderRepository.save(order);
  }

  @Transactional
  public IncreaseQuantityResponse increaseOrderQuantity(Long orderId, IncreaseQuantityRequest request) {
    MealOrder order = mealOrderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));

    if (request == null || request.getNewQuantity() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newQuantity is required");
    }
    int newQuantity = request.getNewQuantity();
    int oldQuantity = order.getQuantity();
    int addedQuantity = newQuantity - oldQuantity;
    if (addedQuantity <= 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newQuantity must be greater than current quantity");
    }
    if (addedQuantity > MAX_ADDED_QUANTITY_PER_MODIFICATION) {
      throw new ApiException(
          HttpStatus.BAD_REQUEST,
          "Cannot add more than " + MAX_ADDED_QUANTITY_PER_MODIFICATION + " portions per increase");
    }

    if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.CONFIRMED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING or CONFIRMED orders can increase quantity");
    }

    LocalDate today = getToday();
    if (!order.getDeliveryDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot increase quantity on or after delivery date");
    }
    if (order.getDeliveryDate().equals(today.plusDays(1))) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Cannot increase quantity after kitchen cutoff time for tomorrow's delivery");
    }

    if (order.getModifyCount() >= MAX_MODIFY_COUNT) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Order has reached maximum quantity increase limit (" + MAX_MODIFY_COUNT + ")");
    }

    int remainingQuota = calculateRemainingQuota(order.getMenuItem(), order.getDeliveryDate());
    if (addedQuantity > remainingQuota) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "Added quantity exceeds remaining daily limit (" + remainingQuota + " remaining)");
    }

    int tier1 = Math.min(addedQuantity, TIER1_LIMIT);
    int tier2 = Math.max(0, addedQuantity - TIER1_LIMIT);
    int fee = (int) (tier1 * (long) order.getUnitPrice() + (tier2 * (long) order.getUnitPrice() * 9L + 5L) / 10L);

    order.setQuantity(newQuantity);
    order.setModifyCount(order.getModifyCount() + 1);
    order.setAddedAmount(order.getAddedAmount() + fee);
    MealOrder savedOrder = mealOrderRepository.save(order);

    OrderQuantityHistory historyRecord = new OrderQuantityHistory();
    historyRecord.setOrder(savedOrder);
    historyRecord.setOldQuantity(oldQuantity);
    historyRecord.setNewQuantity(newQuantity);
    historyRecord.setAddedQuantity(addedQuantity);
    historyRecord.setFee(fee);
    historyRecord.setModifiedDate(today);
    orderQuantityHistoryRepository.save(historyRecord);

    List<OrderQuantityHistory> history =
        orderQuantityHistoryRepository.findByOrderIdOrderByIdAsc(savedOrder.getId());
    return new IncreaseQuantityResponse(savedOrder, fee, history);
  }

  public List<OrderQuantityHistory> getOrderHistory(Long orderId) {
    if (!mealOrderRepository.existsById(orderId)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Order not found");
    }
    return orderQuantityHistoryRepository.findByOrderIdOrderByIdAsc(orderId);
  }

  @Transactional
  public MealOrder deliverOrder(Long orderId, DeliverOrderRequest request) {
    MealOrder order = mealOrderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));

    int lateMinutes = (request == null || request.getLateMinutes() == null) ? 0 : request.getLateMinutes();
    if (lateMinutes < 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "lateMinutes must be a whole number >= 0");
    }

    if (order.getStatus() != OrderStatus.CONFIRMED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only CONFIRMED orders can be delivered");
    }

    LocalDate today = getToday();
    if (!today.equals(order.getDeliveryDate())) {
      throw new ApiException(HttpStatus.CONFLICT, "Order can only be delivered on its scheduled deliveryDate");
    }

    long subtotal = (long) order.getBaseAmount() + order.getAddedAmount();
    int serviceFee = 0;
    if (lateMinutes < LATE_FEE_WAIVER_MINUTES) {
      long roundedUp5Percent = ((subtotal * 5L + 99_999L) / 100_000L) * 1000L;
      serviceFee = (int) Math.min(MAX_SERVICE_FEE, roundedUp5Percent);
    }

    long taxable = subtotal + serviceFee;
    int vatAmount = (int) (((taxable * 8L + 50_000L) / 100_000L) * 1000L);
    int totalAmount = (int) (subtotal + serviceFee + vatAmount);

    order.setLateMinutes(lateMinutes);
    order.setServiceFee(serviceFee);
    order.setVatAmount(vatAmount);
    order.setTotalAmount(totalAmount);
    order.setStatus(OrderStatus.DELIVERED);
    order.setDeliveredDate(today);
    return mealOrderRepository.save(order);
  }

  public DailyReportResponse getDailyReport(String rawDate) {
    LocalDate targetDate = parseStrictDate(rawDate, "date");
    List<MealOrder> delivered =
        mealOrderRepository.findByStatusAndDeliveryDateOrderByIdAsc(OrderStatus.DELIVERED, targetDate);

    int deliveredOrders = delivered.size();
    int deliveredQuantity = delivered.stream().mapToInt(MealOrder::getQuantity).sum();
    int totalDailyLimit = menuItemRepository.findAllByOrderByIdAsc().stream()
        .mapToInt(MenuItem::getDailyLimit)
        .sum();
    int occupancyRate = totalDailyLimit == 0
        ? 0
        : (int) (((long) deliveredQuantity * 100L * 2L + totalDailyLimit) / (2L * totalDailyLimit));
    int revenue = delivered.stream().mapToInt(MealOrder::getTotalAmount).sum();

    return new DailyReportResponse(
        targetDate.toString(),
        deliveredOrders,
        deliveredQuantity,
        totalDailyLimit,
        occupancyRate,
        revenue);
  }
}
