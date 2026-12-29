package com.cateringbox;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cateringbox.controller.MealOrderController;
import com.cateringbox.exception.GlobalExceptionHandler;
import com.cateringbox.model.MealOrder;
import com.cateringbox.model.MenuItem;
import com.cateringbox.model.OrderQuantityHistory;
import com.cateringbox.model.OrderStatus;
import com.cateringbox.repository.MealOrderRepository;
import com.cateringbox.repository.MenuItemRepository;
import com.cateringbox.repository.OrderQuantityHistoryRepository;
import com.cateringbox.service.MealOrderService;
import java.time.LocalDate;
import java.util.ArrayList;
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
class Stage2IncreaseQuantityApiTest {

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
      long id, MenuItem item, String company, String date, int qty, OrderStatus status, int modifyCount) {
    MealOrder o = new MealOrder();
    o.setId(id);
    o.setMenuItem(item);
    o.setCompanyName(company);
    o.setDeliveryDate(LocalDate.parse(date));
    o.setQuantity(qty);
    o.setUnitPrice(item.getUnitPrice());
    o.setBaseAmount(qty * item.getUnitPrice());
    o.setStatus(status);
    o.setModifyCount(modifyCount);
    return o;
  }

  @Test
  void tc42_01_increaseEqualRemainingQuota1To10TierReturns200AndSavesHistory() throws Exception {
    MenuItem m1 = menuItem(1L, "Com ga xoi mo", 45000, 60);
    MealOrder order5 = order(5L, m1, "Cong ty Tan Tien", "2026-12-18", 40, OrderStatus.PENDING, 0);
    List<OrderQuantityHistory> savedHistories = new ArrayList<>();

    when(mealOrderRepository.findById(5L)).thenReturn(Optional.of(order5));
    when(mealOrderRepository.sumReservedQuantity(1L, LocalDate.parse("2026-12-18"), OrderStatus.CANCELLED))
        .thenReturn(55);
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(historyRepository.save(any(OrderQuantityHistory.class))).thenAnswer(inv -> {
      OrderQuantityHistory h = inv.getArgument(0);
      h.setId(1L);
      savedHistories.add(h);
      return h;
    });
    when(historyRepository.findByOrderIdOrderByIdAsc(5L)).thenReturn(savedHistories);

    mockMvc.perform(post("/api/orders/5/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":45}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.order.quantity").value(45))
        .andExpect(jsonPath("$.order.modifyCount").value(1))
        .andExpect(jsonPath("$.order.addedAmount").value(225000))
        .andExpect(jsonPath("$.fee").value(225000))
        .andExpect(jsonPath("$.history.length()").value(1))
        .andExpect(jsonPath("$.history[0].orderId").value(5))
        .andExpect(jsonPath("$.history[0].oldQuantity").value(40))
        .andExpect(jsonPath("$.history[0].newQuantity").value(45))
        .andExpect(jsonPath("$.history[0].addedQuantity").value(5))
        .andExpect(jsonPath("$.history[0].fee").value(225000))
        .andExpect(jsonPath("$.history[0].modifiedDate").value("2026-12-16"));
  }

  @Test
  void tc42_02_increaseAbove10AppliesTieredFee45000x15Equals652500() throws Exception {
    MenuItem m1 = menuItem(1L, "Com ga xoi mo", 45000, 60);
    MealOrder o = order(25L, m1, "Cong ty Test", "2026-12-20", 20, OrderStatus.CONFIRMED, 0);
    List<OrderQuantityHistory> savedHistories = new ArrayList<>();

    when(mealOrderRepository.findById(25L)).thenReturn(Optional.of(o));
    when(mealOrderRepository.sumReservedQuantity(1L, LocalDate.parse("2026-12-20"), OrderStatus.CANCELLED))
        .thenReturn(20);
    when(mealOrderRepository.save(any(MealOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(historyRepository.save(any(OrderQuantityHistory.class))).thenAnswer(inv -> {
      OrderQuantityHistory h = inv.getArgument(0);
      h.setId(2L);
      savedHistories.add(h);
      return h;
    });
    when(historyRepository.findByOrderIdOrderByIdAsc(25L)).thenReturn(savedHistories);

    mockMvc.perform(post("/api/orders/25/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":35}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(652500))
        .andExpect(jsonPath("$.order.addedAmount").value(652500))
        .andExpect(jsonPath("$.order.quantity").value(35));
  }

  @Test
  void tc42_03_04_05_06_and_tc43_01_errorAndCutoffRules() throws Exception {
    MenuItem m1 = menuItem(1L, "Com ga xoi mo", 45000, 60);
    MenuItem m3 = menuItem(3L, "Bun bo Hue", 55000, 40);
    MenuItem m6 = menuItem(6L, "Com ca kho to", 52000, 30);

    MealOrder order5 = order(5L, m1, "Cong ty Tan Tien", "2026-12-18", 40, OrderStatus.PENDING, 0);
    MealOrder order9 = order(9L, m6, "Cong ty Kim Long", "2026-12-20", 18, OrderStatus.PENDING, 2);
    MealOrder order1Today = order(1L, m1, "Cong ty An Phat", "2026-12-16", 30, OrderStatus.CONFIRMED, 0);
    MealOrder order3Tomorrow = order(3L, m3, "Cong ty Sao Viet", "2026-12-17", 25, OrderStatus.CONFIRMED, 0);
    MealOrder order12Delivered = order(12L, m1, "Cong ty Hai Au", "2026-12-18", 35, OrderStatus.DELIVERED, 0);

    when(mealOrderRepository.findById(5L)).thenReturn(Optional.of(order5));
    when(mealOrderRepository.findById(9L)).thenReturn(Optional.of(order9));
    when(mealOrderRepository.findById(1L)).thenReturn(Optional.of(order1Today));
    when(mealOrderRepository.findById(3L)).thenReturn(Optional.of(order3Tomorrow));
    when(mealOrderRepository.findById(12L)).thenReturn(Optional.of(order12Delivered));
    when(mealOrderRepository.findById(999L)).thenReturn(Optional.empty());
    when(mealOrderRepository.sumReservedQuantity(1L, LocalDate.parse("2026-12-18"), OrderStatus.CANCELLED))
        .thenReturn(55);

    // Non-existent order -> 404
    mockMvc.perform(post("/api/orders/999/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":30}
                """))
        .andExpect(status().isNotFound());

    // Invalid newQuantity (<= current, > +30, missing, fractional) -> 400
    mockMvc.perform(post("/api/orders/5/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":40}
                """))
        .andExpect(status().isBadRequest());

    mockMvc.perform(post("/api/orders/5/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":71}
                """))
        .andExpect(status().isBadRequest());

    mockMvc.perform(post("/api/orders/5/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isBadRequest());

    mockMvc.perform(post("/api/orders/5/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":42.5}
                """))
        .andExpect(status().isBadRequest());

    // Exceed remaining quota (6 > 5) -> 409, order not saved
    mockMvc.perform(post("/api/orders/5/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":46}
                """))
        .andExpect(status().isConflict());

    // Modify count already 2 -> 409
    mockMvc.perform(post("/api/orders/9/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":20}
                """))
        .andExpect(status().isConflict());

    // Delivery date <= TODAY -> 409
    mockMvc.perform(post("/api/orders/1/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":35}
                """))
        .andExpect(status().isConflict());

    // TC-4.3-01: Tomorrow delivery (TODAY + 1, past kitchen cutoff) -> 409
    mockMvc.perform(post("/api/orders/3/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":30}
                """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").exists());

    // DELIVERED order -> 409
    mockMvc.perform(post("/api/orders/12/increase-quantity")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"newQuantity":40}
                """))
        .andExpect(status().isConflict());

    verify(mealOrderRepository, never()).save(any(MealOrder.class));
  }

  @Test
  void tc42_07_getOrderHistoryReturns200Or404() throws Exception {
    OrderQuantityHistory h = new OrderQuantityHistory();
    h.setId(1L);
    h.setOrderId(5L);
    h.setOldQuantity(40);
    h.setNewQuantity(45);
    h.setAddedQuantity(5);
    h.setFee(225000);
    h.setModifiedDate(LocalDate.parse("2026-12-16"));

    when(mealOrderRepository.existsById(5L)).thenReturn(true);
    when(mealOrderRepository.existsById(999L)).thenReturn(false);
    when(historyRepository.findByOrderIdOrderByIdAsc(5L)).thenReturn(List.of(h));

    mockMvc.perform(get("/api/orders/5/history"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.orderId").value(5))
        .andExpect(jsonPath("$.history.length()").value(1))
        .andExpect(jsonPath("$.history[0].fee").value(225000));

    mockMvc.perform(get("/api/orders/999/history"))
        .andExpect(status().isNotFound());
  }
}
