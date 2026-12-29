package com.cateringbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cateringbox.controller.MealOrderController;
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

@WebMvcTest(MealOrderController.class)
@Import({MealOrderService.class, GlobalExceptionHandler.class})
class Stage1OrderApiTest {

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private MealOrderRepository mealOrderRepository;

  @MockBean
  private MenuItemRepository menuItemRepository;

  @MockBean
  private OrderQuantityHistoryRepository orderQuantityHistoryRepository;

  private MenuItem menuItem(long id, String name, int price, int limit) {
    MenuItem item = new MenuItem();
    item.setId(id);
    item.setName(name);
    item.setUnitPrice(price);
    item.setDailyLimit(limit);
    return item;
  }

  private MealOrder order(long id, MenuItem item, String company, String date, int qty, OrderStatus status) {
    MealOrder o = new MealOrder();
    o.setId(id);
    o.setMenuItem(item);
    o.setCompanyName(company);
    o.setDeliveryDate(LocalDate.parse(date));
    o.setQuantity(qty);
    o.setUnitPrice(item.getUnitPrice());
    o.setBaseAmount(qty * item.getUnitPrice());
    o.setStatus(status);
    return o;
  }

  @Test
  void tc41_01_createOrderExceedingRemainingQuotaReturns409() throws Exception {
    MenuItem item4 = menuItem(4L, "Com chay thap cam", 40000, 30);
    when(menuItemRepository.findById(4L)).thenReturn(Optional.of(item4));
    when(mealOrderRepository.sumReservedQuantity(4L, LocalDate.parse("2026-12-19"), OrderStatus.CANCELLED))
        .thenReturn(25);

    mockMvc.perform(post("/api/orders")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"menuItemId":4,"companyName":"Cong ty Test","deliveryDate":"2026-12-19","quantity":10}
                """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void tc41_02_createOrderEqualRemainingQuotaReturns201() throws Exception {
    MenuItem item4 = menuItem(4L, "Com chay thap cam", 40000, 30);
    when(menuItemRepository.findById(4L)).thenReturn(Optional.of(item4));
    when(mealOrderRepository.sumReservedQuantity(4L, LocalDate.parse("2026-12-19"), OrderStatus.CANCELLED))
        .thenReturn(25);
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> {
      MealOrder saved = inv.getArgument(0);
      saved.setId(23L);
      return saved;
    });

    mockMvc.perform(post("/api/orders")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"menuItemId":4,"companyName":"Cong ty Test","deliveryDate":"2026-12-19","quantity":5}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.order.id").value(23))
        .andExpect(jsonPath("$.order.quantity").value(5))
        .andExpect(jsonPath("$.order.status").value("PENDING"));
  }

  @Test
  void createOrderWithFractionalQuantityReturns400() throws Exception {
    mockMvc.perform(post("/api/orders")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"menuItemId":4,"companyName":"Cong ty Test","deliveryDate":"2026-12-19","quantity":5.5}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void tc41_04_05_06_filterByDateAndStatus() throws Exception {
    MenuItem m1 = menuItem(1L, "Com ga xoi mo", 45000, 60);
    MenuItem m2 = menuItem(2L, "Com suon nuong", 50000, 50);
    MenuItem m5 = menuItem(5L, "Mi Quang tom thit", 48000, 40);

    List<MealOrder> all = List.of(
        order(5L, m1, "Cong ty Tan Tien", "2026-12-18", 40, OrderStatus.PENDING),
        order(6L, m1, "Cong ty Dai Duong", "2026-12-18", 15, OrderStatus.CONFIRMED),
        order(7L, m5, "Cong ty Nam Son", "2026-12-18", 20, OrderStatus.PENDING),
        order(8L, m2, "Cong ty Bac Ha", "2026-12-18", 12, OrderStatus.CANCELLED),
        order(9L, m2, "Cong ty Kim Long", "2026-12-20", 18, OrderStatus.PENDING)
    );
    when(mealOrderRepository.findAllByOrderByIdAsc()).thenReturn(all);

    mockMvc.perform(get("/api/orders").param("date", "2026-12-18"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders.length()").value(4))
        .andExpect(jsonPath("$.orders[0].id").value(5))
        .andExpect(jsonPath("$.orders[3].id").value(8));

    mockMvc.perform(get("/api/orders").param("date", "2026-12-18").param("status", "PENDING"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orders.length()").value(2))
        .andExpect(jsonPath("$.orders[0].id").value(5))
        .andExpect(jsonPath("$.orders[1].id").value(7));

    mockMvc.perform(get("/api/orders").param("date", "2026-13-01"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void tc41_07_08_09_10_confirmOrderRules() throws Exception {
    MenuItem m2 = menuItem(2L, "Com suon nuong", 50000, 50);
    MealOrder orderTodayPending = order(2L, m2, "Cong ty Minh Long", "2026-12-16", 20, OrderStatus.PENDING);
    MealOrder orderConfirmed = order(1L, m2, "Cong ty An Phat", "2026-12-16", 30, OrderStatus.CONFIRMED);
    MealOrder orderPastPending = order(99L, m2, "Cong ty Cu", "2026-12-15", 10, OrderStatus.PENDING);

    when(mealOrderRepository.findById(2L)).thenReturn(Optional.of(orderTodayPending));
    when(mealOrderRepository.findById(1L)).thenReturn(Optional.of(orderConfirmed));
    when(mealOrderRepository.findById(99L)).thenReturn(Optional.of(orderPastPending));
    when(mealOrderRepository.findById(999L)).thenReturn(Optional.empty());
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    // Confirm PENDING order delivering TODAY -> 200 OK
    mockMvc.perform(post("/api/orders/2/confirm"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.status").value("CONFIRMED"));

    // Confirm non-PENDING order -> 409
    mockMvc.perform(post("/api/orders/1/confirm"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());

    // Confirm non-existent order -> 404
    mockMvc.perform(post("/api/orders/999/confirm"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").exists());

    // Confirm PENDING order with past deliveryDate (< TODAY) -> 409
    mockMvc.perform(post("/api/orders/99/confirm"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());
  }
}
