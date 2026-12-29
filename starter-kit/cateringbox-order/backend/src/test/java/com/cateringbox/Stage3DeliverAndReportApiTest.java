package com.cateringbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cateringbox.controller.MealOrderController;
import com.cateringbox.controller.ReportController;
import com.cateringbox.exception.GlobalExceptionHandler;
import com.cateringbox.model.MealOrder;
import com.cateringbox.model.MenuItem;
import com.cateringbox.model.OrderStatus;
import com.cateringbox.repository.MealOrderRepository;
import com.cateringbox.repository.MenuItemRepository;
import com.cateringbox.repository.OrderQuantityHistoryRepository;
import com.cateringbox.service.MealOrderService;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({MealOrderController.class, ReportController.class})
@Import({MealOrderService.class, GlobalExceptionHandler.class})
class Stage3DeliverAndReportApiTest {

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private MealOrderRepository mealOrderRepository;

  @MockBean
  private MenuItemRepository menuItemRepository;

  @MockBean
  private OrderQuantityHistoryRepository historyRepository;

  private MenuItem menuItem(long id, String name, int price, int limit) {
    MenuItem item = new MenuItem();
    item.setId(id);
    item.setName(name);
    item.setUnitPrice(price);
    item.setDailyLimit(limit);
    return item;
  }

  private MealOrder order(
      long id, MenuItem item, String date, int qty, int baseAmount, int addedAmount, OrderStatus status) {
    MealOrder o = new MealOrder();
    o.setId(id);
    o.setMenuItem(item);
    o.setCompanyName("Cong ty Test");
    o.setDeliveryDate(LocalDate.parse(date));
    o.setQuantity(qty);
    o.setUnitPrice(item.getUnitPrice());
    o.setBaseAmount(baseAmount);
    o.setAddedAmount(addedAmount);
    o.setStatus(status);
    return o;
  }

  @Test
  void tc43_02_deliverOnTimeSubtotal1350000CalculatesExactFeesAndBlocksSubsequentOps() throws Exception {
    MenuItem m1 = menuItem(1L, "Com ga xoi mo", 45000, 60);
    MealOrder order1 = order(1L, m1, "2026-12-16", 30, 1350000, 0, OrderStatus.CONFIRMED);

    when(mealOrderRepository.findById(1L)).thenReturn(Optional.of(order1));
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    // Empty body -> lateMinutes defaults to 0
    mockMvc.perform(post("/api/orders/1/deliver")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.status").value("DELIVERED"))
        .andExpect(jsonPath("$.order.lateMinutes").value(0))
        .andExpect(jsonPath("$.order.serviceFee").value(68000))
        .andExpect(jsonPath("$.order.vatAmount").value(113000))
        .andExpect(jsonPath("$.order.totalAmount").value(1531000))
        .andExpect(jsonPath("$.order.deliveredDate").value("2026-12-16"));

    // Post-condition (TC-4.3-06): after DELIVERED, confirm / increase-quantity / deliver -> 409
    mockMvc.perform(post("/api/orders/1/confirm"))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/orders/1/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":35}
                """))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/orders/1/deliver"))
        .andExpect(status().isConflict());
  }

  @Test
  void deliverCeilingRounding1224000WithLate29AndCap3200000AndLate30Waiver() throws Exception {
    MenuItem m1 = menuItem(1L, "Com ga xoi mo", 45000, 60);
    MealOrder orderCeiling = order(30L, m1, "2026-12-16", 20, 1224000, 0, OrderStatus.CONFIRMED);
    MealOrder orderCap = order(31L, m1, "2026-12-16", 60, 2000000, 1200000, OrderStatus.CONFIRMED);
    MealOrder orderLate30 = order(20L, m1, "2026-12-16", 20, 1100000, 0, OrderStatus.CONFIRMED);

    when(mealOrderRepository.findById(30L)).thenReturn(Optional.of(orderCeiling));
    when(mealOrderRepository.findById(31L)).thenReturn(Optional.of(orderCap));
    when(mealOrderRepository.findById(20L)).thenReturn(Optional.of(orderLate30));
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    // subtotal=1,224,000, lateMinutes=29 -> 5% = 61,200 -> ceiling 62,000; VAT 8% of 1,286,000 = 102,880 -> 103,000; total = 1,389,000
    mockMvc.perform(post("/api/orders/30/deliver")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"lateMinutes":29}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.serviceFee").value(62000))
        .andExpect(jsonPath("$.order.vatAmount").value(103000))
        .andExpect(jsonPath("$.order.totalAmount").value(1389000));

    // subtotal=3,200,000, lateMinutes=0 -> 5% = 160,000 -> capped 150,000; VAT 8% of 3,350,000 = 268,000; total = 3,618,000
    mockMvc.perform(post("/api/orders/31/deliver"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.serviceFee").value(150000))
        .andExpect(jsonPath("$.order.vatAmount").value(268000))
        .andExpect(jsonPath("$.order.totalAmount").value(3618000));

    // TC-4.3-03: subtotal=1,100,000, lateMinutes=30 -> serviceFee=0; VAT=88,000; total=1,188,000
    mockMvc.perform(post("/api/orders/20/deliver")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"lateMinutes":30}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.lateMinutes").value(30))
        .andExpect(jsonPath("$.order.serviceFee").value(0))
        .andExpect(jsonPath("$.order.vatAmount").value(88000))
        .andExpect(jsonPath("$.order.totalAmount").value(1188000));
  }

  @Test
  void tc43_04_05_deliverValidationAndConflictErrors() throws Exception {
    MenuItem m2 = menuItem(2L, "Com suon nuong", 50000, 50);
    MealOrder pendingToday = order(2L, m2, "2026-12-16", 20, 1000000, 0, OrderStatus.PENDING);
    MealOrder confirmedTomorrow = order(3L, m2, "2026-12-17", 25, 1375000, 0, OrderStatus.CONFIRMED);
    MealOrder confirmedToday = order(20L, m2, "2026-12-16", 20, 1100000, 0, OrderStatus.CONFIRMED);

    when(mealOrderRepository.findById(2L)).thenReturn(Optional.of(pendingToday));
    when(mealOrderRepository.findById(3L)).thenReturn(Optional.of(confirmedTomorrow));
    when(mealOrderRepository.findById(20L)).thenReturn(Optional.of(confirmedToday));
    when(mealOrderRepository.findById(999L)).thenReturn(Optional.empty());

    // Not found -> 404
    mockMvc.perform(post("/api/orders/999/deliver"))
        .andExpect(status().isNotFound());

    // Negative / non-numeric / fractional lateMinutes -> 400
    mockMvc.perform(post("/api/orders/20/deliver")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"lateMinutes":-5}
                """))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/orders/20/deliver")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"lateMinutes":"abc"}
                """))
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/orders/20/deliver")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"lateMinutes":10.5}
                """))
        .andExpect(status().isBadRequest());

    // PENDING -> 409
    mockMvc.perform(post("/api/orders/2/deliver"))
        .andExpect(status().isConflict());

    // deliveryDate != TODAY -> 409
    mockMvc.perform(post("/api/orders/3/deliver"))
        .andExpect(status().isConflict());
  }

  @Test
  void tc43_07_08_dailyReportExactSampleDataAndHalfUpRoundingAndInvalidDate() throws Exception {
    List<MenuItem> allItems = List.of(
        menuItem(1L, "Com ga xoi mo", 45000, 60),
        menuItem(2L, "Com suon nuong", 50000, 50),
        menuItem(3L, "Bun bo Hue", 55000, 40),
        menuItem(4L, "Com chay thap cam", 40000, 30),
        menuItem(5L, "Mi Quang tom thit", 48000, 40),
        menuItem(6L, "Com ca kho to", 52000, 30)
    );

    MealOrder o12 = order(12L, allItems.get(0), "2026-12-15", 35, 1575000, 0, OrderStatus.DELIVERED);
    o12.setTotalAmount(1786000);
    MealOrder o13 = order(13L, allItems.get(1), "2026-12-15", 28, 1400000, 0, OrderStatus.DELIVERED);
    o13.setTotalAmount(1512000);
    MealOrder o14 = order(14L, allItems.get(2), "2026-12-15", 22, 550000, 649000, OrderStatus.DELIVERED);
    o14.setTotalAmount(1360000);
    MealOrder o16 = order(16L, allItems.get(3), "2026-12-15", 15, 600000, 0, OrderStatus.DELIVERED);
    o16.setTotalAmount(680000);

    when(menuItemRepository.findAllByOrderByIdAsc()).thenReturn(allItems);
    when(mealOrderRepository.findByStatusAndDeliveryDateOrderByIdAsc(
        OrderStatus.DELIVERED, LocalDate.parse("2026-12-15")))
        .thenReturn(List.of(o12, o13, o14, o16));

    mockMvc.perform(get("/api/reports/daily").param("date", "2026-12-15"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.date").value("2026-12-15"))
        .andExpect(jsonPath("$.deliveredOrders").value(4))
        .andExpect(jsonPath("$.deliveredQuantity").value(100))
        .andExpect(jsonPath("$.totalDailyLimit").value(250))
        .andExpect(jsonPath("$.occupancyRate").value(40))
        .andExpect(jsonPath("$.revenue").value(5338000));

    // Half-up rounding: 90 / 240 = 37.5% -> 38%
    MenuItem limit240 = menuItem(1L, "Test", 40000, 240);
    MealOrder o90 = order(50L, limit240, "2026-12-10", 90, 3600000, 0, OrderStatus.DELIVERED);
    o90.setTotalAmount(4000000);
    when(menuItemRepository.findAllByOrderByIdAsc()).thenReturn(List.of(limit240));
    when(mealOrderRepository.findByStatusAndDeliveryDateOrderByIdAsc(
        OrderStatus.DELIVERED, LocalDate.parse("2026-12-10")))
        .thenReturn(List.of(o90));

    mockMvc.perform(get("/api/reports/daily").param("date", "2026-12-10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.occupancyRate").value(38));

    // Missing or invalid date -> 400
    mockMvc.perform(get("/api/reports/daily"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/daily").param("date", "2026-02-30"))
        .andExpect(status().isBadRequest());
  }
}
